package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleLineRanker
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineAdjustmentReconciler
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeContext
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeContextBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.PendingConsolidationRemovedLines
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStockOverlay
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.stock_reservation.api.StockReserver
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.UUID

@Service
class SaleSessionLineHandler(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionValidator: SaleSessionValidator,
    private val saleSessionUpdateFinalizer: SaleSessionUpdateFinalizer,
    private val saleSessionLineChangeContextBuilder: SaleSessionLineChangeContextBuilder,
    private val saleSessionStockOverlay: SaleSessionStockOverlay,
    private val stockReserver: StockReserver,
    private val saleSessionLineAdjustmentReconciler: SaleSessionLineAdjustmentReconciler,
) {

    // Removals release stock reservations in the database, so this is not a read-only transaction.
    @TransactionalOnLocationSchema
    fun applyLineChanges(sessionId: UUID, requestedLineChanges: SaleSessionLineRequestDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        val lineRequestDto = withoutUpdatesToRemovedLines(requestedLineChanges)
        saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.EDIT_LINES)
        if (lineRequestDto.additions.isNotEmpty()) {
            saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.ADD_LINE)
        }

        val saleSessionLinesByKey = saleSession.saleLines.associateBy { it.identity.key() }
        guardUpdatesTargetExistingLines(lineRequestDto.updates, saleSessionLinesByKey)

        val sessionWithEditedLines = if (lineRequestDto.additions.isEmpty() && lineRequestDto.updates.isEmpty()) {
            saleSession
        } else {
            applyAdditionsAndUpdates(saleSession, lineRequestDto, saleSessionLinesByKey)
        }
        val sessionWithoutRemovedLines = removeLines(sessionWithEditedLines, lineRequestDto.removals)
        val updatedSaleSession = sessionWithoutRemovedLines.copy(productsVersion = saleSession.productsVersion + 1)
        return saleSessionUpdateFinalizer.finalize(saleSessionStockOverlay.populate(updatedSaleSession))
    }

    private fun applyAdditionsAndUpdates(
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

    private fun removeLines(saleSession: SaleSession, removals: List<SessionIdentity>): SaleSession {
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

    private fun guardUpdatesTargetExistingLines(
        updates: List<SaleSessionLineUpdateDto>,
        saleSessionLinesByKey: Map<UUID, SaleSessionLine>,
    ) {
        updates.map { it.identity.key() }
            .filterNot { saleSessionLinesByKey.containsKey(it) }
            .let {
                if (it.isNotEmpty()) {
                    throw LibertyGenericException("Attempted to update a line that is not in the session")
                }
            }
    }

    // A line edited and then removed before the changes were confirmed is only removed.
    private fun withoutUpdatesToRemovedLines(lineRequestDto: SaleSessionLineRequestDto): SaleSessionLineRequestDto {
        val removedLineKeys = lineRequestDto.removals.map { it.key() }.toSet()
        return lineRequestDto.copy(updates = lineRequestDto.updates.filterNot { it.identity.key() in removedLineKeys })
    }

    private fun buildNewSaleSessionLines(
        additions: List<SaleSessionLineAddDto>,
        saleSessionLineChangeContext: SaleSessionLineChangeContext,
        ranks: List<BigDecimal>,
    ): List<SaleSessionLine> {

        return additions.mapIndexed { additionIndex, lineAddDto ->
            val productSummary = saleSessionLineChangeContext.locationProductSummariesById.getValue(lineAddDto.locationProductId)
            val defaultSalePrice = saleSessionLineChangeContext.defaultSalePricesByLocationProductId[lineAddDto.locationProductId]
                ?: throw LibertyGenericException("Product ${productSummary.label} has no default sale price")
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

    fun restoreLine(sessionId: UUID, rowIdentityDto: SaleSessionRowIdentityDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.RESTORE_REMOVED_LINE)
        val updatedSaleSession = PendingConsolidationRemovedLines.restore(saleSession, rowIdentityDto.identity.key())
        return saleSessionUpdateFinalizer.finalize(saleSessionStockOverlay.populate(updatedSaleSession))
    }
}
