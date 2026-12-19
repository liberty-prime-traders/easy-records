package app.myliberty.easy_records.organizations.business.core.payment_method.api

import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.core.account.api.AccountService
import app.myliberty.easy_records.organizations.business.core.payment_method.PaymentAccountValidator
import app.myliberty.easy_records.organizations.business.core.payment_method.PaymentMethodCache
import app.myliberty.easy_records.organizations.business.core.payment_method.PaymentMethodDto
import app.myliberty.easy_records.organizations.business.core.payment_method.PaymentMethodMapper
import app.myliberty.easy_records.platform.business.module.api.ModuleResolver
import app.myliberty.easy_records.util.exceptions.DeletingNonExistingRecordException
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

class PaymentMethodServiceTest {

    private val paymentMethodCache: PaymentMethodCache = mock(PaymentMethodCache::class.java)
    private val moduleResolver: ModuleResolver = mock(ModuleResolver::class.java)
    private val paymentMethodService = PaymentMethodService(
        mock(PaymentMethodMapper::class.java),
        paymentMethodCache,
        mock(PaymentAccountValidator::class.java),
        mock(AccountService::class.java),
        moduleResolver
    )

    @BeforeEach
    fun setSession() {
        SessionContextProvider.setSession(
            SessionContext(organization = OrgSession(id = UUID.randomUUID(), schemaName = "org-a", timezone = "UTC"))
        )
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    @Test
    fun `marking a new payment method as accepted at point of sale is rejected when no location holds Sales`() {
        `when`(moduleResolver.heldAtAnyLocation(SessionContextProvider.getOrganizationId())).thenReturn(emptySet())
        val paymentMethodInsertDto = PaymentMethodInsertDto(
            name = "Till",
            accountCode = "001.001.001",
            acceptedAtPointOfSale = true
        )

        val exception = assertThrows(LibertyGenericException::class.java) {
            paymentMethodService.createPaymentMethod(paymentMethodInsertDto)
        }

        assertEquals(ACCEPTED_AT_POINT_OF_SALE_REQUIRES_SALES, exception.message)
        verify(paymentMethodCache, never()).create(paymentMethodInsertDto)
    }

    @Test
    fun `marking a payment method as accepted at point of sale is rejected when no location holds Sales`() {
        val existingPaymentMethod = PaymentMethodDto(
            id = UUID.randomUUID(),
            createdById = UUID.randomUUID(),
            createdOn = OffsetDateTime.parse("2026-03-01T10:00:00Z"),
            referenceNumber = "PYMT000001",
            name = "Till",
            accountCode = "001.001.001",
            acceptedAtPointOfSale = false
        )
        `when`(paymentMethodCache.getAllPaymentMethods()).thenReturn(listOf(existingPaymentMethod))
        `when`(moduleResolver.heldAtAnyLocation(SessionContextProvider.getOrganizationId())).thenReturn(emptySet())
        val paymentMethodUpdateDto = PaymentMethodUpdateDto(id = existingPaymentMethod.id, acceptedAtPointOfSale = true)

        val exception = assertThrows(LibertyGenericException::class.java) {
            paymentMethodService.updatePaymentMethod(paymentMethodUpdateDto)
        }

        assertEquals(ACCEPTED_AT_POINT_OF_SALE_REQUIRES_SALES, exception.message)
        verify(paymentMethodCache, never()).save(existingPaymentMethod.copy(acceptedAtPointOfSale = true))
    }

    @Test
    fun `deleting a payment method that does not exist is rejected without reaching the repository delete`() {
        val unknownPaymentMethodId = UUID.fromString("00000000-0000-0000-0000-000000000001")

        val exception = assertThrows(DeletingNonExistingRecordException::class.java) {
            paymentMethodService.deletePaymentMethod(unknownPaymentMethodId)
        }

        assertEquals("Attempted to Delete non-existent record", exception.message)
        verify(paymentMethodCache, never()).deletePaymentMethod(unknownPaymentMethodId)
    }

    private companion object {
        const val ACCEPTED_AT_POINT_OF_SALE_REQUIRES_SALES =
            "A Payment Method can only be accepted at Point of Sale when the Sales module is enabled"
    }
}
