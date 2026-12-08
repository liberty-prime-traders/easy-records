package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_adjustment.api.PriceAdjustmentMethod
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentDirection
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.Percentage
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionAdjustmentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionRowIdentityDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionAdjustmentHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionAdjustment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity

@WithDefaultLocationSession
class SaleSessionAdjustmentHandlerActivityTest {

    private val sessionId = UUID.randomUUID()
    private val sessionRef = 7L
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val saleActivityRecorder = mock(SaleActivityRecorder::class.java)
    private val saleSessionAdjustmentHandler = SaleSessionAdjustmentHandler(
        saleSessionStore = saleSessionStore,
        saleSessionValidator = mock(SaleSessionValidator::class.java),
        saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java),
        saleActivityRecorder = saleActivityRecorder,
    )

    @Test
    fun `adding an order-level adjustment writes one adjustment row with the reason`() {
        val adjustmentReasonId = UUID.randomUUID()
        `when`(saleSessionStore.load(sessionId)).thenReturn(savedSession())

        saleSessionAdjustmentHandler.add(
            sessionId,
            SaleSessionAdjustmentAddDto(
                adjustmentReasonId = adjustmentReasonId,
                direction = AdjustmentDirection.DISCOUNT,
                percentage = Percentage.of(BigDecimal("5")),
            ),
        )

        verify(saleActivityRecorder).recordSucceeded(
            activityContext(),
            SaleActivityAction.ADJUSTMENT_ADDED,
            mapOf(
                SaleActivityDetail.ADJUSTMENT_REASON_ID to adjustmentReasonId.toString(),
                SaleActivityDetail.LINE_SCOPED to false,
            ),
        )
    }

    @Test
    fun `removing an adjustment writes one adjustment row with its reason and scope`() {
        val adjustment = SaleSessionAdjustment(
            identity = SessionIdentity.mintFreshIdentity(),
            relatedSaleLineIdentity = null,
            adjustmentReasonId = UUID.randomUUID(),
            direction = AdjustmentDirection.DISCOUNT,
            calculationMethod = PriceAdjustmentMethod.PERCENTAGE,
            value = BigDecimal("5"),
            note = null,
            approvedById = null,
        )
        `when`(saleSessionStore.load(sessionId)).thenReturn(savedSession(listOf(adjustment)))

        saleSessionAdjustmentHandler.remove(sessionId, SaleSessionRowIdentityDto(identity = adjustment.identity))

        verify(saleActivityRecorder).recordSucceeded(
            activityContext(),
            SaleActivityAction.ADJUSTMENT_REMOVED,
            mapOf(
                SaleActivityDetail.ADJUSTMENT_REASON_ID to adjustment.adjustmentReasonId.toString(),
                SaleActivityDetail.LINE_SCOPED to false,
            ),
        )
    }

    private fun savedSession(saleAdjustments: List<SaleSessionAdjustment> = emptyList()): SaleSession =
        SaleSessionBuilder(sessionId)
            .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
            .withSaleAdjustments(saleAdjustments)
            .build()
            .copy(sessionRef = sessionRef)

    private fun activityContext() = SaleActivityContext(sessionId = sessionId, sessionRef = sessionRef, saleIds = emptySet())
}
