package app.myliberty.easy_records.organizations.business.core.contact.api

import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.OffsetDateTime
import java.util.UUID

class ContactTypeAssertionsTest {

    @Test
    fun `each role accepts an active contact holding its own type and returns it unchanged`() {
        val supplierContact = contactDto(setOf(ContactType.SUPPLIER, ContactType.CUSTOMER))
        val lenderContact = contactDto(setOf(ContactType.LENDER))

        assertSame(supplierContact, ContactTypeAssertions.requireActiveSupplier(supplierContact))
        assertSame(supplierContact, ContactTypeAssertions.requireActiveCustomer(supplierContact))
        assertSame(lenderContact, ContactTypeAssertions.requireActiveLender(lenderContact))
    }

    @Test
    fun `each role rejects a contact that holds only another role, naming the role`() {
        val customerOnlyContact = contactDto(setOf(ContactType.CUSTOMER))

        val supplierException = assertThrows(LibertyGenericException::class.java) {
            ContactTypeAssertions.requireActiveSupplier(customerOnlyContact)
        }
        val lenderException = assertThrows(LibertyGenericException::class.java) {
            ContactTypeAssertions.requireActiveLender(customerOnlyContact)
        }
        val customerException = assertThrows(LibertyGenericException::class.java) {
            ContactTypeAssertions.requireActiveCustomer(contactDto(setOf(ContactType.SUPPLIER)))
        }

        assertEquals("Contact Ada is not a supplier", supplierException.message)
        assertEquals("Contact Ada is not a lender", lenderException.message)
        assertEquals("Contact Ada is not a customer", customerException.message)
    }

    @Test
    fun `a suspended or inactive contact is rejected even when it holds the required type`() {
        listOf(ContactStatus.SUSPENDED, ContactStatus.INACTIVE).forEach { status ->
            val unavailableSupplier = contactDto(setOf(ContactType.SUPPLIER), status)

            val exception = assertThrows(LibertyGenericException::class.java) {
                ContactTypeAssertions.requireActiveSupplier(unavailableSupplier)
            }

            assertEquals("Contact Ada is not active", exception.message)
        }
    }

    @Test
    fun `a system contact satisfies none of the business roles`() {
        val systemContact = contactDto(setOf(ContactType.SYSTEM))

        listOf(
            ContactTypeAssertions::requireActiveSupplier,
            ContactTypeAssertions::requireActiveCustomer,
            ContactTypeAssertions::requireActiveLender
        ).forEach { requireRole ->
            assertThrows(LibertyGenericException::class.java) { requireRole(systemContact) }
        }
    }

    private fun contactDto(contactTypes: Set<ContactType>, status: ContactStatus = ContactStatus.ACTIVE) = ContactDto(
        id = UUID.randomUUID(),
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.parse("2026-01-01T10:00:00Z"),
        referenceNumber = "CT000001",
        contactTypes = contactTypes,
        firstName = "Ada",
        status = status
    )
}
