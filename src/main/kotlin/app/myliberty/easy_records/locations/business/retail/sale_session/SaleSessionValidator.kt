package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleConsolidationEligibility
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleHeaderDto
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionAdjustment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionRules
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionTotals
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentDirection
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentReasonService
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.SystemAdjustmentReason
import app.myliberty.easy_records.util.business.Decimals
import app.myliberty.easy_records.util.business.DisplayFormatters
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class SaleSessionValidator(
    private val adjustmentReasonService: AdjustmentReasonService,
    private val locationProductService: LocationProductService,
) {

    fun validate(saleSession: SaleSession) {
        if (!SaleSessionRules.allowsDuplicateProducts(saleSession.kind)) {
            guardNoDuplicateProducts(saleSession.saleLines)
        }
        guardOrderLevelAdjustmentsAllowed(saleSession)
        guardAdjustmentReferences(saleSession)
        guardAdjustmentReasons(saleSession.saleAdjustments)
        guardLineOverrideExclusivity(saleSession)
        val totals = SaleSessionTotalsCalculator.compute(
            saleSession.saleLines, saleSession.saleAdjustments, saleSession.totalPaid()
        )
        guardAmountsWithinMaximum(saleSession, totals)
        guardDiscountCeilings(saleSession, totals)
    }

    private fun guardOrderLevelAdjustmentsAllowed(saleSession: SaleSession) {
        val refusal = SaleSessionRules.refusalOrNull(saleSession.kind, SaleSessionAction.ADD_ORDER_LEVEL_ADJUSTMENT)
            ?: return
        if (saleSession.saleAdjustments.any { it.relatedSaleLineIdentity == null }) throw SaleFailure(
            SaleFailureCode.Adjustment.ORDER_LEVEL_NOT_ALLOWED,
            refusal
        )
    }

    private fun guardAmountsWithinMaximum(saleSession: SaleSession, totals: SaleSessionTotals) {
        saleSession.saleLines.forEach {
            Decimals.requireWithinMaximum(it.lineTotal, Decimals.MAXIMUM_TRANSACTION_AMOUNT, "Line total of ${it.productLabel}")
        }
        saleSession.saleAdjustments.forEach {
            val adjustmentAmount = SaleSessionTotalsCalculator.calculateAdjustmentAmount(it, saleSession.saleLines)
            Decimals.requireWithinMaximum(adjustmentAmount, Decimals.MAXIMUM_TRANSACTION_AMOUNT, "Adjustment amount")
        }
        Decimals.requireWithinMaximum(totals.subtotal, Decimals.MAXIMUM_TRANSACTION_AMOUNT, "Sale subtotal")
        Decimals.requireWithinMaximum(totals.receivableTotal, Decimals.MAXIMUM_TRANSACTION_AMOUNT, "Sale total")
    }

    private fun guardLineOverrideExclusivity(saleSession: SaleSession) {
        val priceOverrideReasonId = adjustmentReasonService.getSystemReasonId(SystemAdjustmentReason.PRICE_OVERRIDE)
        val lineKeysWithOverride = saleSession.saleAdjustments
            .filter { it.isPriceOverride(priceOverrideReasonId) }
            .mapTo(HashSet()) { it.requiredRelatedSaleLineKey() }
        if (lineKeysWithOverride.isEmpty()) return
        val saleSessionLinesByKey = saleSession.saleLines.associateBy { it.identity.key() }
        saleSession.saleAdjustments.forEach { saleSessionAdjustment ->
            val targetLineKey = saleSessionAdjustment.relatedSaleLineIdentity?.key() ?: return@forEach
            if (saleSessionAdjustment.adjustmentReasonId == priceOverrideReasonId) return@forEach
            if (targetLineKey !in lineKeysWithOverride) return@forEach
            val productLabel = saleSessionLinesByKey[targetLineKey]?.productLabel ?: "this line"
            throw SaleFailure(SaleFailureCode.Adjustment.OVERRIDE_WITH_OTHER_ADJUSTMENT, 
                "$productLabel has both a price override and another adjustment — " +
                " Remove the override and use adjustments to update price"
            )
        }
    }

    fun guardReasonIsNotPriceOverride(adjustmentReasonId: UUID) {
        if (adjustmentReasonId == adjustmentReasonService.getSystemReasonId(SystemAdjustmentReason.PRICE_OVERRIDE)) {
            throw SaleFailure(
                SaleFailureCode.Adjustment.PRICE_OVERRIDE_REASON,
                "The Price Override reason is applied by changing a line's price, not by adding an adjustment"
            )
        }
    }

    fun guardAllowed(saleSession: SaleSession, action: SaleSessionAction) {
        if (saleSession.allows(action)) return
        throw SaleFailure(SaleFailureCode.Session.ACTION_NOT_ALLOWED, 
            SaleSessionRules.refusalOrNull(saleSession.kind, action)
                ?: "Sale session is read-only because the underlying sale is ${saleSession.originalStatus}"
        )
    }

    fun canAddPayments(saleSession: SaleSession) {
        guardAllowed(saleSession, SaleSessionAction.ADD_PAYMENT)
        if (!saleSession.canAddPayments()) {
            throw SaleFailure(SaleFailureCode.Payment.SALE_NOT_PAYABLE, 
                "Cannot add a payment because the sale is ${saleSession.originalStatus}"
            )
        }
    }

    fun guardSourceSaleCopyable(sourceSaleStatus: SaleStatus) {
        if (!SaleSessionRules.isCopyable(sourceSaleStatus)) {
            throw SaleFailure(SaleFailureCode.Sale.CONFIRMED_NOT_COPYABLE, "A confirmed sale cannot be copied")
        }
    }

    fun guardConsolidationSelectionSize(selectedSaleCount: Int) {
        if (selectedSaleCount !in MINIMUM_SALES_TO_CONSOLIDATE..MAXIMUM_SALES_TO_CONSOLIDATE) {
            throw SaleFailure(SaleFailureCode.Consolidation.SELECTION_SIZE, 
                "Select between $MINIMUM_SALES_TO_CONSOLIDATE and $MAXIMUM_SALES_TO_CONSOLIDATE sales to consolidate"
            )
        }
    }

    fun guardSingleContactAcrossSales(sourceSaleHeaders: List<SaleHeaderDto>) {
        val distinctContactIds = sourceSaleHeaders.map { it.contactId }.toSet()
        if (distinctContactIds.size > 1) {
            throw SaleFailure(
                SaleFailureCode.Consolidation.MIXED_CONTACTS,
                "Sales for different customers cannot be consolidated"
            )
        }
    }

    fun guardSourceSalesConsolidatable(sourceSaleHeaders: List<SaleHeaderDto>) {
        sourceSaleHeaders.firstOrNull { !SaleSessionRules.isConsolidatable(it.status) }
            ?.let { saleHeader ->
                throw SaleFailure(SaleFailureCode.Consolidation.SALE_NOT_CONSOLIDATABLE, 
                    "Sale ${saleHeader.referenceNumber} is ${saleHeader.status.name.lowercase()}; " +
                        "only draft and confirmed sales can be consolidated"
                )
            }
        if (sourceSaleHeaders.any { SaleConsolidationEligibility.isWalkInSale(it.contactId) }) {
            throw SaleFailure(SaleFailureCode.Consolidation.WALK_IN_SALE, "Walk-in sales cannot be consolidated")
        }
    }

    fun validatedForSave(saleSession: SaleSession, action: SaleSessionAction): SaleSession {
        guardAllowed(saleSession, action)
        val saleSessionWithTotals = SaleSessionTotalsCalculator.recompute(saleSession)
        validate(saleSessionWithTotals)
        guardNoInactiveProducts(saleSessionWithTotals)
        return saleSessionWithTotals
    }

    fun guardNoInactiveProducts(saleSession: SaleSession) {
        locationProductService.guardAllActive(saleSession.saleLines.map { it.locationProductId })
    }

    fun guardNonEmptyLines(saleSession: SaleSession) {
        if (saleSession.saleLines.isEmpty()) {
            throw SaleFailure(SaleFailureCode.Sale.NO_LINES, "Sale must have at least one line")
        }
    }

    fun guardWalkInFullyCovered(saleSession: SaleSession) {
        if (saleSession.walkInIsNotFullyCovered()) {
            throw SaleFailure(
                SaleFailureCode.Payment.WALK_IN_NOT_COVERED,
                "Walk-in sales require full payment coverage"
            )
        }
    }

    fun guardContactUnchangedWhilePaid(saleSession: SaleSession, updatedContactId: UUID) {
        val contactChanges = updatedContactId != saleSession.header.contactId
        if (contactChanges && saleSession.contactIsLockedByPayments()) {
            throw SaleFailure(
                SaleFailureCode.Header.CONTACT_LOCKED_BY_PAYMENTS,
                "The customer cannot change once the sale has a payment; copy the sale instead"
            )
        }
    }

    fun guardPaymentsWithinTotal(saleSession: SaleSession) {
        if (!saleSession.paymentsExceedTotal()) return
        SalePaymentValidator.guardNotExceedingSaleTotal(
            totalSubmitted = saleSession.totals.paymentTotal,
            receivableTotal = saleSession.totals.receivableTotal,
        )
    }

    private fun guardNoDuplicateProducts(saleSessionLines: List<SaleSessionLine>) {
        val locationProductIds = saleSessionLines.map { it.locationProductId }
        if (locationProductIds.size != locationProductIds.toSet().size) {
            throw SaleFailure(SaleFailureCode.Line.DUPLICATE_PRODUCT, "Duplicate products are not allowed in a sale")
        }
    }

    private fun guardAdjustmentReferences(saleSession: SaleSession) {
        val saleSessionLineKeys = saleSession.saleLines.mapTo(HashSet()) { it.identity.key() }
        saleSession.saleAdjustments.forEach { saleSessionAdjustment ->
            val targetLineKey = saleSessionAdjustment.relatedSaleLineIdentity?.key() ?: return@forEach
            if (targetLineKey !in saleSessionLineKeys) {
                throw SaleFailure(
                    SaleFailureCode.Adjustment.LINE_NOT_ON_SALE,
                    "Adjustment references a line that is not on the sale"
                )
            }
        }
    }

    private fun guardAdjustmentReasons(saleSessionAdjustments: List<SaleSessionAdjustment>) {
        saleSessionAdjustments.forEach { saleSessionAdjustment ->
            adjustmentReasonService.requireCanApply(
                saleSessionAdjustment.adjustmentReasonId,
                saleSessionAdjustment.direction,
            )
        }
    }

    private fun guardDiscountCeilings(saleSession: SaleSession, totals: SaleSessionTotals) {
        guardLineDiscountCeilings(saleSession)
        val remainingSubtotalAfterLineDiscounts = totals.subtotal - totals.lineLevelDiscountTotal
        if (totals.orderLevelDiscountTotal > remainingSubtotalAfterLineDiscounts) {
            throw SaleFailure(SaleFailureCode.Adjustment.ORDER_LEVEL_EXCEEDS_SUBTOTAL, 
                "Order-level discount total of ${DisplayFormatters.formatCurrency(totals.orderLevelDiscountTotal)} exceeds " +
                        "remaining subtotal ${DisplayFormatters.formatCurrency(remainingSubtotalAfterLineDiscounts)} " +
                        "(subtotal ${DisplayFormatters.formatCurrency(totals.subtotal)} " +
                        "minus line discounts ${DisplayFormatters.formatCurrency(totals.lineLevelDiscountTotal)})."
            )
        }
    }

    private fun guardLineDiscountCeilings(saleSession: SaleSession) {
        val saleSessionLinesByKey = saleSession.saleLines.associateBy { it.identity.key() }
        val lineDiscountsByLineKey = saleSession.saleAdjustments
            .filter { it.direction == AdjustmentDirection.DISCOUNT && it.relatedSaleLineIdentity != null }
            .groupBy { it.requiredRelatedSaleLineKey() }
        lineDiscountsByLineKey.forEach { (targetLineKey, lineDiscounts) ->
            val targetSaleSessionLine = saleSessionLinesByKey[targetLineKey]
                ?: throw SaleFailure(
                    SaleFailureCode.Adjustment.LINE_NOT_ON_SALE,
                    "Adjustment references a line that is not on the sale"
                )
            val totalDiscountAmount = lineDiscounts.sumOf {
                SaleSessionTotalsCalculator.calculateAdjustmentAmount(it, saleSession.saleLines)
            }
            val lineTotal = targetSaleSessionLine.lineTotal
            if (totalDiscountAmount > lineTotal) {
                throw SaleFailure(SaleFailureCode.Adjustment.LINE_DISCOUNTS_EXCEED_TOTAL, 
                    "On ${targetSaleSessionLine.productLabel}, total discounts of " +
                            "${DisplayFormatters.formatCurrency(totalDiscountAmount)} exceed " +
                            "line total of ${DisplayFormatters.formatCurrency(lineTotal)}."
                )
            }
        }
    }

    private companion object {
        const val MINIMUM_SALES_TO_CONSOLIDATE = 2
        const val MAXIMUM_SALES_TO_CONSOLIDATE = 20
    }
}
