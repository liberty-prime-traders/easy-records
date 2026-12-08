package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_session.payment.StagedPaymentPoster
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleUpdater
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SucceededSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import app.myliberty.easy_records.support.WithDefaultLocationSession
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.Optional
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionHeaderUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionHeaderHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader

@WithDefaultLocationSession
class SaleSessionHeaderHandlerActivityTest {

    private val sessionId = UUID.randomUUID()
    private val sessionRef = 7L
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val saleActivityRecorder = mock(SaleActivityRecorder::class.java)
    private val saleSessionHeaderHandler = SaleSessionHeaderHandler(
        saleSessionStore = saleSessionStore,
        saleSessionValidator = mock(SaleSessionValidator::class.java),
        contactService = mock(ContactService::class.java),
        saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java),
        saleUpdater = mock(SaleUpdater::class.java),
        stagedPaymentPoster = mock(StagedPaymentPoster::class.java) { it.getArgument<SaleSession>(0) },
        saleActivityRecorder = saleActivityRecorder,
    )

    @Test
    fun `changing the contact writes one contact row with the previous and new contact`() {
        val previousContactId = UUID.randomUUID()
        val newContactId = UUID.randomUUID()
        `when`(saleSessionStore.load(sessionId)).thenReturn(savedSession(previousContactId))

        saleSessionHeaderHandler.update(sessionId, SaleSessionHeaderUpdateDto(contactId = Optional.of(newContactId)))

        verify(saleActivityRecorder).recordSucceededAll(
            listOf(
                SucceededSaleActivity(
                    SaleActivityContext(sessionId = sessionId, sessionRef = sessionRef, saleIds = emptySet()),
                    SaleActivityAction.CONTACT_CHANGED,
                    mapOf(
                        SaleActivityDetail.BEFORE to previousContactId.toString(),
                        SaleActivityDetail.AFTER to newContactId.toString(),
                    ),
                )
            )
        )
    }

    @Test
    fun `an edit that changes no header field writes one unchanged notes row`() {
        `when`(saleSessionStore.load(sessionId)).thenReturn(savedSession(UUID.randomUUID()))

        saleSessionHeaderHandler.update(sessionId, SaleSessionHeaderUpdateDto())

        verify(saleActivityRecorder).recordSucceeded(
            SaleActivityContext(sessionId = sessionId, sessionRef = sessionRef, saleIds = emptySet()),
            SaleActivityAction.NOTES_CHANGED,
            mapOf(SaleActivityDetail.CHANGED to false),
        )
    }

    private fun savedSession(contactId: UUID): SaleSession = SaleSessionBuilder(sessionId)
        .withHeader(SaleSessionHeader(null, contactId, null, null, null))
        .build()
        .copy(sessionRef = sessionRef)
}
