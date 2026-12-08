package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.UUID

@WithDefaultLocationSession
class SaleSessionInMemoryStoreTest {

    private val saleSessionInMemoryStore = SaleSessionInMemoryStore()

    @Test
    fun `loading a session that was never saved is refused with its id, loadOrNull returns nothing`() {
        val unknownSessionId = UUID.randomUUID()

        val refusal = assertThrows(LibertyGenericException::class.java) {
            saleSessionInMemoryStore.load(unknownSessionId)
        }

        assertEquals("Sale session $unknownSessionId not found or expired", refusal.message)
        assertNull(saleSessionInMemoryStore.loadOrNull(unknownSessionId))
    }

    @Test
    fun `a saved session of a sale is found as that sale's open session until it is deleted`() {
        val saleId = UUID.randomUUID()
        val savedSession = sessionOfSale(saleId)
        saleSessionInMemoryStore.save(savedSession)

        assertEquals(savedSession, saleSessionInMemoryStore.findOpenSessionForSale(saleId))

        saleSessionInMemoryStore.delete(savedSession.sessionId)

        assertNull(saleSessionInMemoryStore.findOpenSessionForSale(saleId))
        assertNull(saleSessionInMemoryStore.loadOrNull(savedSession.sessionId))
    }

    @Test
    fun `deleting one session leaves the open session of another sale alone`() {
        val deletedSession = sessionOfSale(UUID.randomUUID())
        val keptSaleId = UUID.randomUUID()
        val keptSession = sessionOfSale(keptSaleId)
        saleSessionInMemoryStore.save(deletedSession)
        saleSessionInMemoryStore.save(keptSession)

        saleSessionInMemoryStore.delete(deletedSession.sessionId)

        assertEquals(keptSession, saleSessionInMemoryStore.findOpenSessionForSale(keptSaleId))
    }

    @Test
    fun `an unsaved cart has no sale index entry and deleting an unknown session is harmless`() {
        val cart = sessionOfSale(null)
        saleSessionInMemoryStore.save(cart)

        assertEquals(cart, saleSessionInMemoryStore.load(cart.sessionId))
        saleSessionInMemoryStore.delete(UUID.randomUUID())
        assertNull(saleSessionInMemoryStore.findOpenSessionForSale(UUID.randomUUID()))
    }

    private fun sessionOfSale(saleId: UUID?): SaleSession =
        SaleSessionBuilder(UUID.randomUUID())
            .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
            .build()
            .copy(saleId = saleId, saleVersion = saleId?.let { 1L })
}
