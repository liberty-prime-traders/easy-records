package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentDirection
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.Percentage
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionAdjustmentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionRowIdentityDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionAdjustmentHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity

@WithDefaultLocationSession
class SaleSessionAdjustmentHandlerRefusalTest {

    private val sessionId = UUID.randomUUID()
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java)
    private val saleActivityRecorder = mock(SaleActivityRecorder::class.java)
    private val saleSessionAdjustmentHandler = SaleSessionAdjustmentHandler(
        saleSessionStore = saleSessionStore,
        saleSessionValidator = mock(SaleSessionValidator::class.java),
        saleSessionUpdateFinalizer = saleSessionUpdateFinalizer,
        saleActivityRecorder = saleActivityRecorder,
    )

    @Test
    fun `a line adjustment pointing at a line that is not on the session is refused and nothing is written`() {
        `when`(saleSessionStore.load(sessionId)).thenReturn(emptySession())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            saleSessionAdjustmentHandler.add(
                sessionId,
                SaleSessionAdjustmentAddDto(
                    relatedSaleLineIdentity = SessionIdentity.mintFreshIdentity(),
                    adjustmentReasonId = UUID.randomUUID(),
                    direction = AdjustmentDirection.DISCOUNT,
                    percentage = Percentage.of(BigDecimal("5")),
                ),
            )
        }

        assertEquals("Adjustment references a line that is not on the sale", refusal.message)
        verifyNoInteractions(saleSessionUpdateFinalizer, saleActivityRecorder)
    }

    @Test
    fun `removing an adjustment that is not on the session is refused and nothing is written`() {
        `when`(saleSessionStore.load(sessionId)).thenReturn(emptySession())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            saleSessionAdjustmentHandler.remove(
                sessionId, SaleSessionRowIdentityDto(identity = SessionIdentity.mintFreshIdentity())
            )
        }

        assertEquals("Adjustment not found on session", refusal.message)
        verifyNoInteractions(saleSessionUpdateFinalizer, saleActivityRecorder)
    }

    private fun emptySession(): SaleSession =
        SaleSessionBuilder(sessionId)
            .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
            .build()
}
