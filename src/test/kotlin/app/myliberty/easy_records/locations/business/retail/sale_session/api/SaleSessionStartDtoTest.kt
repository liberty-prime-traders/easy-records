package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionStartDto

class SaleSessionStartDtoTest {

    private val contactId = UUID.randomUUID()
    private val saleId = UUID.randomUUID()
    private val copyFromSaleId = UUID.randomUUID()

    @Test
    fun `a start with no source is refused`() {
        val refusal = assertThrows(LibertyGenericException::class.java) { SaleSessionStartDto() }

        assertEquals(
            "Either contactId, saleId or copyFromSaleId must be provided when starting a new Sale Session",
            refusal.message,
        )
    }

    @Test
    fun `a start that both edits a sale and copies a sale is refused`() {
        val refusal = assertThrows(LibertyGenericException::class.java) {
            SaleSessionStartDto(saleId = saleId, copyFromSaleId = copyFromSaleId)
        }

        assertEquals("A Sale Session cannot both edit a sale and copy from a sale", refusal.message)
    }

    @Test
    fun `a start from a contact, from a sale to edit, or from a sale to copy is accepted`() {
        assertEquals(contactId, SaleSessionStartDto(contactId = contactId).contactId)
        assertEquals(saleId, SaleSessionStartDto(saleId = saleId).saleId)
        assertEquals(copyFromSaleId, SaleSessionStartDto(copyFromSaleId = copyFromSaleId).copyFromSaleId)
    }
}
