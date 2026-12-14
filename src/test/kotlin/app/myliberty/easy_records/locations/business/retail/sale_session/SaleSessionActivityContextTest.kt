package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.support.WithDefaultLocationSession
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID

@WithDefaultLocationSession
class SaleSessionActivityContextTest {

    @Test
    fun `a session saved before session refs existed has no activity context`() {
        val session = sessionWith(sessionRef = null)

        assertNull(session.activityContextOrNull())
    }

    @Test
    fun `a session with no sale yet carries its ref and no sale id`() {
        val session = sessionWith(sessionRef = 42L)

        val context = session.activityContextOrNull()!!

        assertEquals(session.sessionId, context.sessionId)
        assertEquals(42L, context.sessionRef)
        assertEquals(emptySet<UUID>(), context.saleIds)
    }

    @Test
    fun `a session linked to a sale carries that sale id`() {
        val saleId = UUID.randomUUID()
        val session = sessionWith(sessionRef = 42L).copy(saleId = saleId)

        assertEquals(setOf(saleId), session.activityContextOrNull()!!.saleIds)
    }

    private fun sessionWith(sessionRef: Long?) = SaleSessionBuilder(UUID.randomUUID())
        .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
        .build()
        .copy(sessionRef = sessionRef)
}
