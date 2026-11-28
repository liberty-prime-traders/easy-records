package app.myliberty.easy_records.locations.business.retail.sale

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleSaveRequest
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import java.time.OffsetDateTime
import java.util.UUID

class SaleValidatorGuardsTest {

    @BeforeEach
    fun setSession() {
        SessionContextProvider.setSession(
            SessionContext(
                organization = OrgSession(id = UUID.randomUUID(), schemaName = "org-a", timezone = "UTC"),
                location = LocationSession(id = UUID.randomUUID(), schemaName = "loc-1")
            )
        )
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    private fun saveRequest(preAllocatedReferenceNumber: String?) = SaleSaveRequest(
        saleId = null,
        expectedVersion = null,
        contactId = UUID.randomUUID(),
        soldById = null,
        dateSold = null,
        notes = null,
        saleLines = emptyList(),
        saleAdjustments = emptyList(),
        salePayments = emptyList(),
        preAllocatedReferenceNumber = preAllocatedReferenceNumber
    )

    @Test
    fun `a confirm that carries a pre-allocated reference is refused`() {
        val exception = assertThrows<LibertyGenericException> {
            SaleValidator.guardNoPreAllocatedReferenceOnConfirm(saveRequest("SAL000001"))
        }

        assertEquals("A reference number can only be pre-allocated when saving a draft", exception.message)
    }

    @Test
    fun `a confirm without a pre-allocated reference is accepted`() {
        assertDoesNotThrow { SaleValidator.guardNoPreAllocatedReferenceOnConfirm(saveRequest(null)) }
    }

    @Test
    fun `an existing sale cannot be given a pre-allocated reference`() {
        val exception = assertThrows<LibertyGenericException> {
            SaleValidator.guardNoPreAllocatedReferenceOnExistingSale(saveRequest("SAL000001"))
        }

        assertEquals("A reference number can only be pre-allocated for a new sale", exception.message)
    }

    @Test
    fun `an existing sale without a pre-allocated reference is accepted`() {
        assertDoesNotThrow { SaleValidator.guardNoPreAllocatedReferenceOnExistingSale(saveRequest(null)) }
    }

    @Test
    fun `a sale dated tomorrow is refused naming the date`() {
        val tomorrow: OffsetDateTime = DateTimes.Offset.Now.organization().plusDays(1)

        val exception = assertThrows<LibertyGenericException> { SaleValidator.guardDateSoldIsNotFuture(tomorrow) }

        assertEquals(
            "Sale date must be today or in the past. Provided date: ${tomorrow.toLocalDate()}", exception.message
        )
    }

    @Test
    fun `a sale dated today or earlier is accepted`() {
        val now = DateTimes.Offset.Now.organization()

        assertDoesNotThrow { SaleValidator.guardDateSoldIsNotFuture(now) }
        assertDoesNotThrow { SaleValidator.guardDateSoldIsNotFuture(now.minusDays(3)) }
    }
}
