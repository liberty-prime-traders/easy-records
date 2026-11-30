package app.myliberty.easy_records.locations.business.retail.sale_activity_backfill

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityBackfillEvent
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductSummaryDto
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import java.math.BigDecimal
import java.util.UUID

class SaleActivityBackfillDetailsTest {

    private val locationProductId = UUID.randomUUID()
    private val paymentMethodId = UUID.randomUUID()
    private val baseUnitId = UUID.randomUUID()
    private val pieceUnitId = UUID.randomUUID()
    private val productSummariesById = mapOf(
        locationProductId to LocationProductSummaryDto(
            id = locationProductId,
            referenceNumber = "LP000001",
            orgProductId = UUID.randomUUID(),
            productName = "Rice",
            productGroupName = "Grains",
            baseUnitId = baseUnitId,
        )
    )
    private val quantityBreakdown = mock(QuantityBreakdown::class.java)
    private val quantityBreakdownsByBaseUnitId = mapOf(baseUnitId to quantityBreakdown)
    private val paymentMethodNamesById = mapOf(paymentMethodId to "Cash")

    @Test
    fun `every backfilled row carries the backfilled flag so reporting can tell it from live history`() {
        val details = SaleActivityBackfillDetails.forEvent(
            event(SaleActivityAction.SALE_CONFIRMED),
            productSummariesById,
            quantityBreakdownsByBaseUnitId,
            paymentMethodNamesById
        )

        assertEquals(mapOf(SaleActivityDetail.BACKFILLED to true), details)
    }

    @Test
    fun `a quantity change renders the product and both quantities the way the live recorder does`() {
        `when`(quantityBreakdown.renderUserProvided(BigDecimal("2.0000"), pieceUnitId)).thenReturn("2 Pieces")
        `when`(quantityBreakdown.renderUserProvided(BigDecimal("3.5000"), pieceUnitId)).thenReturn("3.5 Pieces")
        val details = SaleActivityBackfillDetails.forEvent(
            event(
                SaleActivityAction.LINE_QUANTITY_CHANGED,
                beforeValue = "2.0000",
                afterValue = "3.5000",
                locationProductId = locationProductId,
                unitId = pieceUnitId,
                previousUnitId = pieceUnitId
            ),
            productSummariesById,
            quantityBreakdownsByBaseUnitId,
            paymentMethodNamesById
        )

        assertEquals("LP000001 - Rice", details[SaleActivityDetail.PRODUCT])
        assertEquals("2 Pieces", details[SaleActivityDetail.BEFORE])
        assertEquals("3.5 Pieces", details[SaleActivityDetail.AFTER])
    }

    @Test
    fun `a payment names its method and carries the void reason only when it has one`() {
        val paymentAdded = SaleActivityBackfillDetails.forEvent(
            event(SaleActivityAction.PAYMENT_ADDED, paymentMethodId = paymentMethodId, amount = BigDecimal("10.00")),
            productSummariesById,
            quantityBreakdownsByBaseUnitId,
            paymentMethodNamesById
        )
        val paymentVoided = SaleActivityBackfillDetails.forEvent(
            event(
                SaleActivityAction.PAYMENT_VOIDED,
                paymentMethodId = paymentMethodId,
                amount = BigDecimal("10.00"),
                reason = "Wrong tender"
            ),
            productSummariesById,
            quantityBreakdownsByBaseUnitId,
            paymentMethodNamesById
        )

        assertEquals("Cash", paymentAdded[SaleActivityDetail.PAYMENT_METHOD])
        assertEquals(false, paymentAdded.containsKey(SaleActivityDetail.REASON))
        assertEquals("Wrong tender", paymentVoided[SaleActivityDetail.REASON])
    }

    @Test
    fun `an adjustment keeps the reason id for the history screen to name and whether it was line scoped`() {
        val adjustmentReasonId = UUID.randomUUID()

        val details = SaleActivityBackfillDetails.forEvent(
            event(SaleActivityAction.ADJUSTMENT_ADDED, adjustmentReasonId = adjustmentReasonId, lineScoped = true),
            productSummariesById,
            quantityBreakdownsByBaseUnitId,
            paymentMethodNamesById
        )

        assertEquals(adjustmentReasonId.toString(), details[SaleActivityDetail.ADJUSTMENT_REASON_ID])
        assertEquals(true, details[SaleActivityDetail.LINE_SCOPED])
    }

    @Test
    fun `a void and a discard both carry their reason`() {
        val voidedReason = SaleActivityBackfillDetails.forEvent(
            event(SaleActivityAction.SALE_VOIDED, reason = "Customer cancelled"),
            productSummariesById,
            quantityBreakdownsByBaseUnitId,
            paymentMethodNamesById
        )[SaleActivityDetail.REASON]
        val discardedReason = SaleActivityBackfillDetails.forEvent(
            event(SaleActivityAction.SALE_DISCARDED, reason = "Changed my mind"),
            productSummariesById,
            quantityBreakdownsByBaseUnitId,
            paymentMethodNamesById
        )[SaleActivityDetail.REASON]

        assertEquals("Customer cancelled", voidedReason)
        assertEquals("Changed my mind", discardedReason)
    }

    @Test
    fun `a date sold change is rendered as the UTC instant the live recorder writes`() {
        val details = SaleActivityBackfillDetails.forEvent(
            event(
                SaleActivityAction.DATE_SOLD_CHANGED,
                beforeValue = "2026-01-05T10:00:00Z",
                afterValue = "2026-01-06T10:00:00.500000Z"
            ),
            productSummariesById,
            quantityBreakdownsByBaseUnitId,
            paymentMethodNamesById
        )

        assertEquals("2026-01-05T10:00:00Z", details[SaleActivityDetail.BEFORE])
        assertEquals("2026-01-06T10:00:00.500Z", details[SaleActivityDetail.AFTER])
    }

    private fun event(
        action: SaleActivityAction,
        beforeValue: String? = null,
        afterValue: String? = null,
        locationProductId: UUID? = null,
        paymentMethodId: UUID? = null,
        amount: BigDecimal? = null,
        reason: String? = null,
        adjustmentReasonId: UUID? = null,
        lineScoped: Boolean? = null,
        unitId: UUID? = null,
        previousUnitId: UUID? = null,
    ) = SaleActivityBackfillEvent(
        saleId = UUID.randomUUID(),
        occurredOnEpochMillis = 1_700_000_000_000L,
        createdById = UUID.randomUUID(),
        action = action,
        beforeValue = beforeValue,
        afterValue = afterValue,
        locationProductId = locationProductId,
        paymentMethodId = paymentMethodId,
        amount = amount,
        reason = reason,
        adjustmentReasonId = adjustmentReasonId,
        lineScoped = lineScoped,
        unitId = unitId,
        previousUnitId = previousUnitId,
    )
}
