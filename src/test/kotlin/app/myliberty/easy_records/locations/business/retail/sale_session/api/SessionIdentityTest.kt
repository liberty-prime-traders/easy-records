package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity

class SessionIdentityTest {

    private val persistedId = UUID.randomUUID()
    private val transientId = UUID.randomUUID()

    @Test
    fun `an identity with only a persisted id is accepted`() {
        assertEquals(persistedId, SessionIdentity(id = persistedId).id)
    }

    @Test
    fun `an identity with only a transient id is accepted`() {
        assertEquals(transientId, SessionIdentity(transientId = transientId).transientId)
    }

    @Test
    fun `an identity with neither id is refused`() {
        val refusal = assertThrows(LibertyGenericException::class.java) { SessionIdentity() }

        assertEquals("SessionIdentity requires exactly one of id or transientId", refusal.message)
    }

    @Test
    fun `an identity with both ids is refused`() {
        val refusal = assertThrows(LibertyGenericException::class.java) {
            SessionIdentity(id = persistedId, transientId = transientId)
        }

        assertEquals("SessionIdentity requires exactly one of id or transientId", refusal.message)
    }
}
