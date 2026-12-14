package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.LineQuantities
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionRules
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.PendingConsolidationRemovedLines
import app.myliberty.easy_records.locations.business.retail.stock_reservation.api.StockReserver
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.util.UUID

@Component
class SaleSessionLineChangeApplier(
    private val saleSessionLineChangeContextBuilder: SaleSessionLineChangeContextBuilder,
    private val saleSessionLineAdjustmentReconciler: SaleSessionLineAdjustmentReconciler,
    private val stockReserver: StockReserver,
) {

    fun applyAdditionsAndUpdates(
        saleSession: SaleSession,
        lineRequestDto: SaleSessionLineRequestDto,
        saleSessionLinesByKey: Map<UUID, SaleSessionLine>,
    ): SaleSession {
        val saleSessionLineChangeContext = saleSessionLineChangeContextBuilder.buildContext(
            additions = lineRequestDto.additions,
            updates = lineRequestDto.updates,
            saleSessionLinesByKey = saleSessionLinesByKey,
        )

        val newSaleSessionLines = buildNewSaleSessionLines(
            lineRequestDto.additions,
            saleSessionLineChangeContext,
            SaleLineRanker.ranksAboveAll(saleSession.saleLines, lineRequestDto.additions.size),
        )
        val mutatedExistingLines = applyUpdatesToExistingLines(
            existingSaleLines = saleSession.saleLines,
            updates = lineRequestDto.updates,
            saleSessionLineChangeContext = saleSessionLineChangeContext,
        )
        val effectiveSaleLines = buildList {
            addAll(newSaleSessionLines)
            addAll(mutatedExistingLines)
        }
        val effectiveSaleLinesByKey = effectiveSaleLines.associateBy { it.identity.key() }
        val updatedSaleAdjustments = saleSessionLineAdjustmentReconciler.reconcile(
            preUpdateSaleAdjustments = saleSession.saleAdjustments,
            preUpdateSaleSessionLinesByKey = saleSessionLinesByKey,
            postUpdateSaleSessionLinesByKey = effectiveSaleLinesByKey,
            updates = lineRequestDto.updates,
        )
        return saleSession.copy(saleLines = effectiveSaleLines, saleAdjustments = updatedSaleAdjustments)
    }

    fun removeLines(saleSession: SaleSession, removals: List<SessionIdentity>): SaleSession {
        val removedLineKeys = removals.map { it.key() }.distinct()
        if (removedLineKeys.isEmpty()) return saleSession
        val persistedSaleLineIds = saleSession.saleLines
            .filter { it.identity.key() in removedLineKeys }
            .mapNotNull { it.identity.id }
        if (persistedSaleLineIds.isNotEmpty()) {
            stockReserver.clearBySaleLineIds(persistedSaleLineIds)
        }
        return removedLineKeys.fold(saleSession) { sessionSoFar, removedLineKey ->
            if (SaleSessionRules.keepsRemovedLines(sessionSoFar.kind)) {
                PendingConsolidationRemovedLines.remove(sessionSoFar, removedLineKey)
            } else {
                sessionSoFar.withoutLine(removedLineKey)
            }
        }
    }

    private fun buildNewSaleSessionLines(
        additions: List<SaleSessionLineAddDto>,
        saleSessionLineChangeContext: SaleSessionLineChangeContext,
        ranks: List<BigDecimal>,
    ): List<SaleSessionLine> {

        return additions.mapIndexed { additionIndex, lineAddDto ->
            val productSummary = saleSessionLineChangeContext.locationProductSummariesById.getValue(lineAddDto.locationProductId)
            val defaultSalePrice = saleSessionLineChangeContext.defaultSalePricesByLocationProductId[lineAddDto.locationProductId]
                ?: throw SaleFailure(
                    SaleFailureCode.Line.NO_DEFAULT_PRICE,
                    "Product ${productSummary.label} has no default sale price"
                )
            val storageUnitsPerBaseUnit = saleSessionLineChangeContext.storageUnitsPerBaseUnitByBaseUnitId.getValue(productSummary.baseUnitId)
            SaleSessionLine(
                identity = SessionIdentity.mintFreshIdentity(),
                locationProductId = lineAddDto.locationProductId,
                productLabel = productSummary.label,
                productPrintLabel = productSummary.printLabel,
                userProvidedQuantity = lineAddDto.userProvidedQuantity.toBigDecimal(),
                unitId = productSummary.baseUnitId,
                baseUnitId = productSummary.baseUnitId,
                storageUnitsPerUserProvidedUnit = storageUnitsPerBaseUnit,
                lineTotal = SaleSessionLine.lineTotal(
                    defaultSalePrice,
                    LineQuantities(
                        userProvidedQuantity = lineAddDto.userProvidedQuantity.toBigDecimal(),
                        storageUnitsPerUserProvidedUnit = storageUnitsPerBaseUnit,
                        storageUnitsPerBaseUnit = storageUnitsPerBaseUnit,
                    ),
                ),
                defaultSalePrice = defaultSalePrice,
                rank = ranks[additionIndex],
            )
        }
    }

    private fun applyUpdatesToExistingLines(
        existingSaleLines: List<SaleSessionLine>,
        updates: List<SaleSessionLineUpdateDto>,
        saleSessionLineChangeContext: SaleSessionLineChangeContext,
    ): List<SaleSessionLine> {
        val updatesByLineKey = updates.associateBy { it.identity.key() }
        return existingSaleLines.map { saleSessionLine ->
            val lineUpdateDto = updatesByLineKey[saleSessionLine.identity.key()] ?: return@map saleSessionLine
            val storageUnitsPerUserProvidedUnit = saleSessionLineChangeContext.newStorageUnitsPerUserProvidedUnitByLineKey[saleSessionLine.identity.key()]
                ?: saleSessionLine.storageUnitsPerUserProvidedUnit
            saleSessionLine.copy(
                userProvidedQuantity = lineUpdateDto.userProvidedQuantity.toBigDecimal(),
                unitId = lineUpdateDto.unitId,
                storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
                lineTotal = SaleSessionLine.lineTotal(
                    saleSessionLine.defaultSalePrice,
                    LineQuantities(
                        userProvidedQuantity = lineUpdateDto.userProvidedQuantity.toBigDecimal(),
                        storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
                        storageUnitsPerBaseUnit = saleSessionLineChangeContext.storageUnitsPerBaseUnitByBaseUnitId.getValue(saleSessionLine.baseUnitId),
                    ),
                ),
            )
        }
    }
}
