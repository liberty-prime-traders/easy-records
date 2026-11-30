package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityBackfillRepository
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.stereotype.Service
import java.util.UUID

// Short-lived: deleted with the sale activity backfill once every organization has run it.
@Service
@TransactionalOnLocationSchema
class SaleActivityBackfillStore(
    private val saleActivityBackfillRepository: SaleActivityBackfillRepository,
    private val objectMapper: ObjectMapper,
) {

    private val actionsByCode = SaleActivityAction.entries.associateBy { it.code }

    fun findSaleIdsWithoutActivityAfter(afterSaleId: UUID, batchSize: Int): List<UUID> =
        saleActivityBackfillRepository.findSaleIdsWithoutActivityAfter(afterSaleId, batchSize)

    fun findAuditedEvents(saleIds: Collection<UUID>): List<SaleActivityBackfillEvent> =
        saleActivityBackfillRepository.findAuditedEvents(saleIds).map { row ->
            SaleActivityBackfillEvent(
                saleId = row.saleId,
                occurredOnEpochMillis = row.occurredOnEpochMillis,
                createdById = row.createdById,
                action = actionsByCode.getValue(row.actionCode),
                beforeValue = row.beforeValue,
                afterValue = row.afterValue,
                locationProductId = row.locationProductId,
                paymentMethodId = row.paymentMethodId,
                amount = row.amount,
                reason = row.reason,
                adjustmentReasonId = row.adjustmentReasonId,
                lineScoped = row.lineScoped,
                unitId = row.unitId,
                previousUnitId = row.previousUnitId,
            )
        }

    fun allocateSessionRef(): Long = saleActivityBackfillRepository.nextSessionRef()

    fun insertAll(saleActivityBackfillInserts: List<SaleActivityBackfillInsert>) {
        saleActivityBackfillInserts.forEach { saleActivityBackfillInsert ->
            val storedDetails = saleActivityBackfillInsert.details.mapKeys { (detail, _) -> detail.key }
            saleActivityBackfillRepository.insertBackfilledRow(
                referenceNumber = saleActivityBackfillInsert.referenceNumber,
                saleId = saleActivityBackfillInsert.saleId,
                sessionId = saleActivityBackfillInsert.sessionId,
                sessionRef = saleActivityBackfillInsert.sessionRef,
                actionCode = saleActivityBackfillInsert.action.code,
                outcomeCode = SaleActivityOutcome.SUCCEEDED.code,
                createdById = saleActivityBackfillInsert.createdById,
                occurredOnEpochMillis = saleActivityBackfillInsert.occurredOnEpochMillis,
                detailsJson = objectMapper.writeValueAsString(storedDetails),
            )
        }
    }
}
