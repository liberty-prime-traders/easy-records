package app.myliberty.easy_records.locations.business.retail.sale_session.api.model

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.enums.SystemContact
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import java.time.OffsetDateTime
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionRules

data class SaleSession(
    val sessionId: UUID,
    val locationId: UUID,
    val saleId: UUID?,
    val saleVersion: Long?,
    val productsVersion: Long,
    val productsReservedAtVersion: Long,
    val originalStatus: SaleStatus,
    val createdById: UUID,
    val createdAt: OffsetDateTime,
    val lastUpdatedAt: OffsetDateTime,
    val lastAccessedById: UUID,
    val lastAccessedAt: OffsetDateTime,
    val header: SaleSessionHeader,
    val saleLines: List<SaleSessionLine>,
    val saleAdjustments: List<SaleSessionAdjustment>,
    val salePayments: List<SaleSessionPayment>,
    val totals: SaleSessionTotals,
    val kind: SaleSessionKind = SaleSessionKind.SALE,
    val pendingConsolidation: PendingConsolidation? = null,
    val sessionRef: Long? = null,
    val lastProcessedScanBatchId: UUID? = null,
) {

    init {
        val isPendingConsolidation = kind == SaleSessionKind.PENDING_CONSOLIDATION
        if (isPendingConsolidation != (pendingConsolidation != null)) {
            throw SaleFailure(SaleFailureCode.Session.INCONSISTENT_CONSOLIDATION_DATA, 
                "SaleSession $sessionId of kind $kind has inconsistent pending consolidation data"
            )
        }
        if (isPendingConsolidation && (saleId != null || saleVersion != null || salePayments.isNotEmpty())) {
            throw SaleFailure(SaleFailureCode.Session.CONSOLIDATION_HAS_SALE_DATA, 
                "SaleSession $sessionId is a pending consolidation, so it has no sale id, sale version or payments"
            )
        }
    }

    val showUnreservedChangesWarning: Boolean =
        SaleSessionRules.reservesStock(kind) && productsReservedAtVersion < productsVersion

    fun mutable(): Boolean =
        originalStatus == SaleStatus.DRAFT

    fun requiredPendingConsolidation(): PendingConsolidation = pendingConsolidation
        ?: throw SaleFailure(
            SaleFailureCode.Session.NOT_PENDING_CONSOLIDATION,
            "SaleSession $sessionId is not a pending consolidation"
        )

    fun requiredSaleId(): UUID = saleId
        ?: throw SaleFailure(
            SaleFailureCode.Session.MISSING_SALE_ID,
            "SaleSession $sessionId with status $originalStatus is missing its saleId"
        )

    fun totalPaid() =
        salePayments.filter { it.voidedReason == null }.sumOf { it.amount }

    fun allows(action: SaleSessionAction): Boolean =
        SaleSessionRules.allows(kind, action) && (!action.needsMutableSale() || mutable())

    // A saved payment reached the ledger, and a voided one stays on the sale as history, so either keeps the
    // customer fixed. Payments still in the session have identity.id == null and do not.
    fun contactIsLockedByPayments(): Boolean = salePayments.any { it.identity.id != null }

    fun isWalkIn(): Boolean = header.contactId == SystemContact.WALK_IN.id

    fun walkInIsNotFullyCovered(): Boolean =
        header.contactId == SystemContact.WALK_IN.id && totals.paymentTotal < totals.receivableTotal

    fun paymentsExceedTotal(): Boolean =
        totals.receivableTotal.signum() > 0 && totals.paymentTotal > totals.receivableTotal

    fun canAddPayments(): Boolean {
        if (!SaleSessionRules.allows(kind, SaleSessionAction.ADD_PAYMENT)) return false
        if (totals.paymentTotal >= totals.receivableTotal) return false
        return originalStatus == SaleStatus.DRAFT || originalStatus == SaleStatus.CONFIRMED
    }

    fun withoutLine(targetLineKey: UUID): SaleSession {
        if (saleLines.none { it.lineKey == targetLineKey }) throw SaleFailure(
            SaleFailureCode.Line.NOT_ON_SESSION,
            "Line not found on session"
        )
        return copy(
            saleLines = saleLines.filter { it.lineKey != targetLineKey },
            saleAdjustments = saleAdjustments.filter { it.relatedSaleLineIdentity?.key() != targetLineKey },
        )
    }

    fun markTouched(userId: UUID): SaleSession {
        val now = DateTimes.Offset.Now.organization()
        return copy(lastUpdatedAt = now, lastAccessedById = userId, lastAccessedAt = now)
    }

    fun markVisited(userId: UUID): SaleSession =
        copy(lastAccessedById = userId, lastAccessedAt = DateTimes.Offset.Now.organization())

}
