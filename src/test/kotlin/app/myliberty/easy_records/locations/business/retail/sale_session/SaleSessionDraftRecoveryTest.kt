package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityLog
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.support.WithDefaultLocationSession
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.util.UUID

@WithDefaultLocationSession
class SaleSessionDraftRecoveryTest {

    private val sessionId = UUID.randomUUID()
    private val savedSaleId = UUID.randomUUID()
    private val saleActivityLog = mock(SaleActivityLog::class.java)
    private val saleSessionLoader = mock(SaleSessionLoader::class.java)
    private val saleSessionDraftRecovery = SaleSessionDraftRecovery(saleActivityLog, saleSessionLoader)

    @Test
    fun `a session that never saw its saved draft is rebuilt from it and keeps its own ref and creator`() {
        val staleSession = neverSavedSession().copy(sessionRef = 77L)
        val loadedSession = savedSession().copy(sessionRef = null, createdById = UUID.randomUUID())
        `when`(saleActivityLog.draftSaleIdOfSession(sessionId)).thenReturn(savedSaleId)
        `when`(saleSessionLoader.loadFromSale(sessionId, savedSaleId)).thenReturn(loadedSession)

        val recoveredSession = saleSessionDraftRecovery.recoverIfAlreadySaved(staleSession)

        assertEquals(savedSaleId, recoveredSession.saleId)
        assertEquals(77L, recoveredSession.sessionRef)
        assertEquals(staleSession.createdById, recoveredSession.createdById)
        assertEquals(staleSession.createdAt, recoveredSession.createdAt)
    }

    @Test
    fun `a never-saved session with no saved draft is returned as it is`() {
        val staleSession = neverSavedSession()
        `when`(saleActivityLog.draftSaleIdOfSession(sessionId)).thenReturn(null)

        assertSame(staleSession, saleSessionDraftRecovery.recoverIfAlreadySaved(staleSession))
        verify(saleSessionLoader, never()).loadFromSale(sessionId, savedSaleId)
    }

    @Test
    fun `a session that already knows its sale is returned without any lookup`() {
        val knownSession = savedSession()

        assertSame(knownSession, saleSessionDraftRecovery.recoverIfAlreadySaved(knownSession))
        verifyNoInteractions(saleActivityLog, saleSessionLoader)
    }

    private fun neverSavedSession(): SaleSession =
        SaleSessionBuilder(sessionId).withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null)).build()

    private fun savedSession(): SaleSession =
        SaleSessionBuilder(sessionId)
            .linkedToPersistedSale(savedSaleId, 1L, SaleStatus.DRAFT)
            .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
            .build()
}
