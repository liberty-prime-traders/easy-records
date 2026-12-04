package app.myliberty.easy_records.locations.business.retail.sale_activity_backfill

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityBackfillEvent
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityBackfillInsert
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityBackfillStore
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import app.myliberty.easy_records.util.business.reference_number.ReferenceNumberGenerator
import app.myliberty.easy_records.util.model.TableName
import org.springframework.stereotype.Service
import java.util.UUID

// Short-lived: deleted with the rest of the sale activity backfill once every organization has run it.
@Service
@TransactionalOnLocationSchema
class LocationSaleActivityBackfiller(
    private val saleActivityBackfillStore: SaleActivityBackfillStore,
    private val locationProductDataFetcher: LocationProductDataFetcher,
    private val paymentMethodDataFetcher: PaymentMethodDataFetcher,
    private val quantityBreakdownFactory: QuantityBreakdownFactory,
    private val referenceNumberGenerator: ReferenceNumberGenerator,
) {

    // One call is one transaction, so the caller loops with the last id it got back until it returns null.
    fun backfillNextBatch(afterSaleId: UUID, dryRun: Boolean): SaleActivityBackfillBatch? {
        val saleIds = saleActivityBackfillStore.findSaleIdsWithoutActivityAfter(afterSaleId, BATCH_SIZE)
        if (saleIds.isEmpty()) return null

        val saleActivityBackfillEvents = saleActivityBackfillStore.findAuditedEvents(saleIds)
        val saleIdsWithHistory = saleActivityBackfillEvents.map { it.saleId }.toSet()
        if (!dryRun && saleActivityBackfillEvents.isNotEmpty()) {
            insertEvents(saleActivityBackfillEvents)
        }
        return SaleActivityBackfillBatch(
            lastSaleId = saleIds.last(),
            saleCount = saleIds.size,
            salesWithoutAuditHistoryCount = saleIds.count { it !in saleIdsWithHistory },
            activityRowCount = saleActivityBackfillEvents.size,
        )
    }

    private fun insertEvents(saleActivityBackfillEvents: List<SaleActivityBackfillEvent>) {
        val productSummariesById = locationProductDataFetcher
            .findSummaryByIds(saleActivityBackfillEvents.mapNotNull { it.locationProductId }.distinct())
        val quantityBreakdownsByBaseUnitId = quantityBreakdownFactory
            .forBaseUnits(productSummariesById.values.map { it.baseUnitId })
        val paymentMethodNamesById = paymentMethodDataFetcher.getNamesById()
        val referenceNumbers = referenceNumberGenerator
            .generateBulk(TableName.SALE_ACTIVITY, saleActivityBackfillEvents.size)
        val sessionIdsBySaleId = mutableMapOf<UUID, UUID>()
        val sessionRefsBySaleId = mutableMapOf<UUID, Long>()

        val saleActivityBackfillInserts = saleActivityBackfillEvents.mapIndexed { eventIndex, backfillEvent ->
            val saleId = backfillEvent.saleId
            val sessionId = sessionIdsBySaleId.getOrPut(saleId) { UUID.randomUUID() }
            val sessionRef = sessionRefsBySaleId.getOrPut(saleId) { saleActivityBackfillStore.allocateSessionRef() }
            SaleActivityBackfillInsert(
                referenceNumber = referenceNumbers[eventIndex],
                saleId = saleId,
                sessionId = sessionId,
                sessionRef = sessionRef,
                action = backfillEvent.action,
                createdById = backfillEvent.createdById,
                occurredOnEpochMillis = backfillEvent.occurredOnEpochMillis,
                details = SaleActivityBackfillDetails.forEvent(
                    backfillEvent,
                    productSummariesById,
                    quantityBreakdownsByBaseUnitId,
                    paymentMethodNamesById
                ),
            )
        }
        saleActivityBackfillStore.insertAll(saleActivityBackfillInserts)
    }

    private companion object {
        const val BATCH_SIZE = 200
    }
}
