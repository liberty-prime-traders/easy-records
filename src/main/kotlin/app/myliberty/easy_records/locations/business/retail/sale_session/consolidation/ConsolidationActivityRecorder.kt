package app.myliberty.easy_records.locations.business.retail.sale_session.consolidation

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleLineDto
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SucceededSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.util.UUID

@Component
class ConsolidationActivityRecorder(
    private val saleActivityRecorder: SaleActivityRecorder,
    private val quantityBreakdownFactory: QuantityBreakdownFactory,
) {

    fun allocateSessionRef(): Long = saleActivityRecorder.allocateSessionRef()

    fun recordStarted(startContext: SaleActivityContext, sourceSaleReferenceNumbers: List<String>) {
        saleActivityRecorder.recordSucceeded(
            startContext,
            SaleActivityAction.CONSOLIDATION_STARTED,
            mapOf(SaleActivityDetail.CONSOLIDATING to sourceSaleReferenceNumbers.sorted().joinToString(", ")),
        )
    }

    fun recordStartFailed(sourceSaleIds: Set<UUID>, failure: SaleFailure) {
        saleActivityRecorder.recordFailedInNewSession(
            saleActivityAction = failure.action ?: SaleActivityAction.CONSOLIDATION_STARTED,
            saleFailureCode = failure.code,
            failureMessage = failure.message,
            involvedSaleIds = sourceSaleIds + failure.saleIds,
        )
    }

    fun recordGenerateFailed(pendingContext: SaleActivityContext?, sourceSaleIds: Set<UUID>, failure: SaleFailure) {
        if (pendingContext == null || sourceSaleIds.isEmpty()) return
        saleActivityRecorder.recordFailed(
            saleActivityContext = pendingContext.copy(saleIds = emptySet()),
            saleActivityAction = failure.action ?: SaleActivityAction.CONSOLIDATION_GENERATED,
            saleFailureCode = failure.code,
            failureMessage = failure.message,
            involvedSaleIds = sourceSaleIds,
        )
    }

    fun recordDiscarded(pendingContext: SaleActivityContext) {
        saleActivityRecorder.recordSucceeded(pendingContext, SaleActivityAction.CONSOLIDATION_DISCARDED)
    }

    fun recordGenerated(
        draftContext: SaleActivityContext,
        consolidatedSaleReferenceNumber: String,
        sourceSaleReferenceNumbersById: Map<UUID, String>,
        sourceLinesBySaleId: Map<UUID, List<SaleLineDto>>,
        mergedSaleLines: List<SaleSessionLine>,
        reviewedProductLines: ReviewedProductLines,
    ) {
        val breakdownsByBaseUnitId = quantityBreakdownFactory.forBaseUnits(
            sourceLinesBySaleId.values.flatten().map { it.baseUnitId } + mergedSaleLines.map { it.baseUnitId }
        )
        val sourceQuantitiesByLocationProductId = sourceLinesBySaleId
            .flatMap { (sourceSaleId, sourceLines) ->
                sourceLines.map { sourceLine ->
                    val renderedQuantity = breakdownsByBaseUnitId.getValue(sourceLine.baseUnitId)
                        .renderUserProvided(sourceLine.userProvidedQuantity, sourceLine.unitId)
                    val sourceSaleReferenceNumber = sourceSaleReferenceNumbersById.getValue(sourceSaleId)
                    SourceLineQuantity(
                        sourceSaleId = sourceSaleId,
                        locationProductId = sourceLine.locationProductId,
                        sourceSaleReferenceNumber = sourceSaleReferenceNumber,
                        renderedQuantity = renderedQuantity,
                        storageQuantity = storageQuantityOf(
                            sourceLine.userProvidedQuantity,
                            sourceLine.storageUnitsPerUserProvidedUnit,
                        ),
                    )
                }
            }
            .sortedBy { it.sourceSaleReferenceNumber }
            .groupBy { it.locationProductId }
        val carriedSourceQuantitiesByLocationProductId = sourceQuantitiesByLocationProductId
            .mapValues { (locationProductId, sourceQuantities) ->
                sourceQuantities.filter { sourceQuantity ->
                    reviewedProductLines.carriesSourceLine(locationProductId, sourceQuantity.sourceSaleReferenceNumber)
                }
            }
        val mergedLineByLocationProductId = mergedSaleLines.associateBy { it.locationProductId }

        val generatedRows = mutableListOf<SucceededSaleActivity>()
        generatedRows += SucceededSaleActivity(
            draftContext,
            SaleActivityAction.CONSOLIDATION_GENERATED,
            mapOf(
                SaleActivityDetail.CONSOLIDATED_SALES to
                    sourceSaleReferenceNumbersById.values.sorted().joinToString(", "),
            ),
        )
        sourceLinesBySaleId.forEach { (sourceSaleId, sourceLines) ->
            val sourceContext = draftContext.copy(saleIds = setOf(sourceSaleId))
            sourceLines.forEach { sourceLine ->
                val sourceQuantities = sourceQuantitiesByLocationProductId.getValue(sourceLine.locationProductId)
                val ownQuantity = sourceQuantities.single { it.sourceSaleId == sourceSaleId }
                val carriedSourceQuantities =
                    carriedSourceQuantitiesByLocationProductId.getValue(sourceLine.locationProductId)
                val ownLineCarried = carriedSourceQuantities.contains(ownQuantity)
                val mergedLine = mergedLineByLocationProductId[sourceLine.locationProductId]
                generatedRows += if (mergedLine == null || !ownLineCarried) {
                    SucceededSaleActivity(
                        sourceContext,
                        SaleActivityAction.LINE_REMOVED,
                        mapOf(
                            SaleActivityDetail.PRODUCT to sourceLine.productPrintLabel,
                            SaleActivityDetail.QUANTITY to ownQuantity.renderedQuantity,
                            SaleActivityDetail.LEFT_OUT_OF to consolidatedSaleReferenceNumber,
                        ),
                    )
                } else {
                    SucceededSaleActivity(
                        sourceContext,
                        SaleActivityAction.LINE_CONSOLIDATED,
                        movedLineDetails(
                            sourceLine.productPrintLabel,
                            ownQuantity,
                            carriedSourceQuantities - ownQuantity,
                            consolidatedSaleReferenceNumber,
                            MergedQuantity.of(mergedLine, breakdownsByBaseUnitId),
                        ),
                    )
                }
            }
        }
        mergedSaleLines.forEach { mergedLine ->
            val sourceQuantities = carriedSourceQuantitiesByLocationProductId[mergedLine.locationProductId].orEmpty()
            val mergedQuantity = MergedQuantity.of(mergedLine, breakdownsByBaseUnitId)
            val quantityDetail = if (sourceQuantities.size > 1) {
                SaleActivityDetail.DISTRIBUTION to distributionOf(sourceQuantities, mergedQuantity)
            } else {
                SaleActivityDetail.QUANTITY to mergedQuantity.asEntered
            }
            generatedRows += SucceededSaleActivity(
                draftContext,
                SaleActivityAction.LINE_CONSOLIDATED,
                mapOf(SaleActivityDetail.PRODUCT to mergedLine.productPrintLabel, quantityDetail),
            )
        }
        saleActivityRecorder.recordSucceededAll(generatedRows)
    }

    private fun movedLineDetails(
        productPrintLabel: String,
        ownQuantity: SourceLineQuantity,
        otherSourceQuantities: List<SourceLineQuantity>,
        consolidatedSaleReferenceNumber: String,
        mergedQuantity: MergedQuantity,
    ): Map<SaleActivityDetail, Any?> {
        val combinedWithOtherSales = otherSourceQuantities.isNotEmpty()
        val quantityChanged = mergedQuantity.storageQuantity.compareTo(ownQuantity.storageQuantity) != 0
        return buildMap<SaleActivityDetail, Any?> {
            put(SaleActivityDetail.PRODUCT, productPrintLabel)
            put(SaleActivityDetail.QUANTITY, ownQuantity.renderedQuantity)
            put(SaleActivityDetail.MOVED_TO, consolidatedSaleReferenceNumber)
            if (combinedWithOtherSales) {
                put(SaleActivityDetail.COMBINED_WITH, otherSourceQuantities.joinToString(", ") { it.fromSourceSale })
            }
            if (combinedWithOtherSales || quantityChanged) {
                put(SaleActivityDetail.TOTAL, mergedQuantity.brokenDown)
            }
        }
    }

    private fun distributionOf(sourceQuantities: List<SourceLineQuantity>, mergedQuantity: MergedQuantity): String {
        val sourceTerms = sourceQuantities.joinToString(" + ") { it.inDistribution }
        return "$sourceTerms = ${mergedQuantity.brokenDown}"
    }

    private data class SourceLineQuantity(
        val sourceSaleId: UUID,
        val locationProductId: UUID,
        val sourceSaleReferenceNumber: String,
        val renderedQuantity: String,
        val storageQuantity: BigDecimal,
    ) {
        val fromSourceSale: String get() = "$renderedQuantity from $sourceSaleReferenceNumber"
        val inDistribution: String get() = "$renderedQuantity ($sourceSaleReferenceNumber)"
    }

    private data class MergedQuantity(val asEntered: String, val brokenDown: String, val storageQuantity: BigDecimal) {
        companion object {
            fun of(mergedLine: SaleSessionLine, breakdownsByBaseUnitId: Map<UUID, QuantityBreakdown>): MergedQuantity {
                val quantityBreakdown = breakdownsByBaseUnitId.getValue(mergedLine.baseUnitId)
                val userProvidedQuantity = mergedLine.userProvidedQuantity
                val storageUnitsPerUserProvidedUnit = mergedLine.storageUnitsPerUserProvidedUnit
                val storageQuantity = storageQuantityOf(userProvidedQuantity, storageUnitsPerUserProvidedUnit)
                return MergedQuantity(
                    asEntered = quantityBreakdown.renderUserProvided(userProvidedQuantity, mergedLine.unitId),
                    brokenDown = quantityBreakdown.render(ExactQuantity.ofStorage(storageQuantity)),
                    storageQuantity = storageQuantity,
                )
            }
        }
    }

    private companion object {
        fun storageQuantityOf(userProvidedQuantity: BigDecimal, storageUnitsPerUserProvidedUnit: Long): BigDecimal =
            ExactQuantity.ofStorageFromUserProvided(userProvidedQuantity, storageUnitsPerUserProvidedUnit)
                .toStorageQuantity()
    }
}
