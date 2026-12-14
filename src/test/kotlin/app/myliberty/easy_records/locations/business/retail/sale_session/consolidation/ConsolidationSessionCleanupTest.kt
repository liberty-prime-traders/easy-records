package app.myliberty.easy_records.locations.business.retail.sale_session.consolidation

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.InOrder
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import java.util.UUID

class ConsolidationSessionCleanupTest {

    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val consolidationSessionCleanup = ConsolidationSessionCleanup(saleSessionStore)
    private val pendingSessionId = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        SessionContextProvider.setSession(
            SessionContext(
                systemUserId = UUID.randomUUID(),
                organization = OrgSession(id = UUID.randomUUID(), schemaName = "org-a", timezone = "UTC"),
                location = LocationSession(id = UUID.randomUUID(), schemaName = "loc-1"),
            )
        )
    }

    private fun newSession(): SaleSession = SaleSessionBuilder(UUID.randomUUID())
        .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
        .build()

    @Test
    fun `the pending session is deleted before the new session is saved`() {
        val newSession = newSession()

        consolidationSessionCleanup.replace(newSession, emptyList(), pendingSessionId)

        val callOrder: InOrder = inOrder(saleSessionStore)
        callOrder.verify(saleSessionStore).delete(pendingSessionId)
        callOrder.verify(saleSessionStore).save(newSession)
    }

    @Test
    fun `without a pending session only the new session is saved`() {
        val newSession = newSession()

        consolidationSessionCleanup.replace(newSession, emptyList(), null)

        verify(saleSessionStore).save(newSession)
        verify(saleSessionStore, never()).delete(pendingSessionId)
    }
}
