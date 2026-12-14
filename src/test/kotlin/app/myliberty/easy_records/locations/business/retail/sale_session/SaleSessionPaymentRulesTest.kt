package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionTotals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class SaleSessionPaymentRulesTest {

    private fun session(originalStatus: SaleStatus, receivable: String, paid: String) = SaleSession(
        sessionId = UUID.randomUUID(),
        locationId = UUID.randomUUID(),
        saleId = null,
        saleVersion = null,
        productsVersion = 0L,
        productsReservedAtVersion = 0L,
        originalStatus = originalStatus,
        createdById = UUID.randomUUID(),
        createdAt = OffsetDateTime.now(),
        lastUpdatedAt = OffsetDateTime.now(),
        lastAccessedById = UUID.randomUUID(),
        lastAccessedAt = OffsetDateTime.now(),
        header = SaleSessionHeader(
            referenceNumber = null, contactId = UUID.randomUUID(), soldById = null, dateSold = null, notes = null
        ),
        saleLines = emptyList(),
        saleAdjustments = emptyList(),
        salePayments = emptyList(),
        totals = SaleSessionTotals.ZERO.copy(receivableTotal = BigDecimal(receivable), paymentTotal = BigDecimal(paid))
    )

    @Test
    fun `payments can be added to a draft or confirmed sale that is not yet fully paid`() {
        assertTrue(session(SaleStatus.DRAFT, "30.00", "0.00").canAddPayments())
        assertTrue(session(SaleStatus.CONFIRMED, "30.00", "29.99").canAddPayments())
    }

    @Test
    fun `no payment can be added once the sale is fully paid`() {
        assertFalse(session(SaleStatus.CONFIRMED, "30.00", "30.00").canAddPayments())
        assertFalse(session(SaleStatus.DRAFT, "30.00", "31.00").canAddPayments())
    }

    @Test
    fun `no payment can be added to a voided or discarded sale`() {
        assertFalse(session(SaleStatus.VOIDED, "30.00", "0.00").canAddPayments())
        assertFalse(session(SaleStatus.DISCARDED, "30.00", "0.00").canAddPayments())
    }

    @Test
    fun `payments exceed the total only when the total is positive and the payments are above it`() {
        assertTrue(session(SaleStatus.DRAFT, "30.00", "30.01").paymentsExceedTotal())
        assertFalse(session(SaleStatus.DRAFT, "30.00", "30.00").paymentsExceedTotal())
        assertFalse(session(SaleStatus.DRAFT, "0.00", "5.00").paymentsExceedTotal())
    }
}
