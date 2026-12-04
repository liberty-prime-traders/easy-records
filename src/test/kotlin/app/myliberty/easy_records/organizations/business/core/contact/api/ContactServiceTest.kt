package app.myliberty.easy_records.organizations.business.core.contact.api

import app.myliberty.easy_records.organizations.business.core.contact.ContactCache
import app.myliberty.easy_records.organizations.business.core.contact.ContactResponseMapperImpl
import app.myliberty.easy_records.organizations.business.core.contact.ContactValidator
import app.myliberty.easy_records.organizations.business.core.contact_opening_balance.api.ContactOpeningBalanceReader
import app.myliberty.easy_records.organizations.business.core.ledger.api.SubledgerBalanceDto
import app.myliberty.easy_records.organizations.business.core.ledger.api.SubledgerEntryResponse
import app.myliberty.easy_records.organizations.business.core.ledger.api.SubledgerService
import app.myliberty.easy_records.util.business.MoneyDisplay
import app.myliberty.easy_records.util.business.mappers.MoneyQualifier
import app.myliberty.easy_records.util.business.mappers.StringQualifier
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import app.myliberty.easy_records.util.paging.PageRequest
import app.myliberty.easy_records.util.paging.PageResponse
import app.myliberty.easy_records.util.ui_models.BalanceEffect
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class ContactServiceTest {

    private val contactCache = mock(ContactCache::class.java)
    private val subledgerService = mock(SubledgerService::class.java)
    private val userQualifier = mock(UserQualifier::class.java)
    private val contactOpeningBalanceReader = mock(ContactOpeningBalanceReader::class.java)

    private val createdById = UUID.randomUUID()

    private val contactService = ContactService(
        ContactResponseMapperImpl(userQualifier, StringQualifier, MoneyQualifier),
        contactCache,
        mock(ContactValidator::class.java),
        subledgerService,
        contactOpeningBalanceReader
    )

    @Test
    fun `creating a contact opens its subledger balance and reports it as zero`() {
        val contactInsertDto = ContactInsertDto(
            contactTypes = setOf(ContactType.CUSTOMER),
            identityType = IdentityType.INDIVIDUAL,
            firstName = "Ada"
        )
        `when`(contactCache.create(contactInsertDto)).thenReturn(
            ContactDto(
                id = UUID.randomUUID(),
                createdById = createdById,
                createdOn = OffsetDateTime.parse("2026-01-01T10:00:00Z"),
                referenceNumber = "CT000001",
                contactTypes = contactInsertDto.contactTypes,
                firstName = "Ada"
            )
        )
        `when`(userQualifier.getCreatorFullName(createdById)).thenReturn("Test User")

        val contactResponseDto = contactService.createContact(contactInsertDto)

        verify(subledgerService).openBalance("CT000001")
        assertEquals(MoneyDisplay.of(BigDecimal.ZERO), contactResponseDto.receivableBalance)
        assertEquals(MoneyDisplay.of(BigDecimal.ZERO), contactResponseDto.payableBalance)
    }

    @Test
    fun `reconciling subledger balances covers every contact`() {
        `when`(contactCache.getAllContacts()).thenReturn(listOf(contactDto("CT000001"), contactDto("CT000002")))

        contactService.reconcileSubledgerBalances()

        verify(subledgerService).reconcileBalances(setOf("CT000001", "CT000002"))
    }

    @Test
    fun `the contact response carries the net opening balance and its effect`() {
        `when`(contactCache.getAllContacts()).thenReturn(listOf(contactDto("CT000001"), contactDto("CT000002")))
        `when`(userQualifier.getCreatorFullName(createdById)).thenReturn("Test User")
        `when`(contactOpeningBalanceReader.getOpeningBalances(setOf("CT000001", "CT000002"))).thenReturn(
            mapOf("CT000001" to SubledgerBalanceDto(payable = BigDecimal("40.00"), receivable = BigDecimal("100.00")))
        )

        val contactResponsesByReference = contactService.getAllContacts().associateBy { it.referenceNumber }

        val withOpeningBalance = contactResponsesByReference.getValue("CT000001")
        assertEquals(MoneyDisplay.of(BigDecimal("60.00")), withOpeningBalance.netOpeningBalance)
        assertEquals(BalanceEffect.ADDS, withOpeningBalance.netOpeningBalanceEffect)
        val withoutOpeningBalance = contactResponsesByReference.getValue("CT000002")
        assertEquals(MoneyDisplay.of(BigDecimal.ZERO), withoutOpeningBalance.netOpeningBalance)
        assertEquals(BalanceEffect.ZERO, withoutOpeningBalance.netOpeningBalanceEffect)
    }

    @Test
    fun `a contact's ledger is read by its reference number with the requested cursor and size`() {
        val contactDto = contactDto("CT000007")
        `when`(contactCache.getAllContacts()).thenReturn(listOf(contactDto("CT000001"), contactDto))
        val expectedPage = PageResponse<SubledgerEntryResponse, String>("cursor-2", true, emptyList())
        `when`(subledgerService.getEntries("CT000007", "cursor-1", 25)).thenReturn(expectedPage)

        val pageResponse = contactService.getLedger(contactDto.id, PageRequest("cursor-1", 25, ContactLedgerSearchParameters()))

        assertSame(expectedPage, pageResponse)
    }

    @Test
    fun `the ledger of an unknown contact is rejected before any entry is read`() {
        `when`(contactCache.getAllContacts()).thenReturn(listOf(contactDto("CT000001")))

        assertThrows(UpdatingNonExistingRecordException::class.java) {
            contactService.getLedger(UUID.randomUUID(), PageRequest("", 20, ContactLedgerSearchParameters()))
        }

        verifyNoInteractions(subledgerService)
    }

    @Test
    fun `a contact holding the required type is accepted`() {
        val supplierContact = contactDto("CT000001")
            .copy(contactTypes = setOf(ContactType.SUPPLIER, ContactType.CUSTOMER))
        `when`(contactCache.getAllContacts()).thenReturn(listOf(supplierContact))

        assertSame(supplierContact, contactService.requireActiveSupplier(supplierContact.id))
    }

    @Test
    fun `an unknown contact is rejected as missing`() {
        `when`(contactCache.getAllContacts()).thenReturn(emptyList())

        assertThrows(UpdatingNonExistingRecordException::class.java) {
            contactService.requireActiveSupplier(UUID.randomUUID())
        }
    }

    private fun contactDto(referenceNumber: String) = ContactDto(
        id = UUID.randomUUID(),
        createdById = createdById,
        createdOn = OffsetDateTime.parse("2026-01-01T10:00:00Z"),
        referenceNumber = referenceNumber,
        contactTypes = setOf(ContactType.CUSTOMER),
        firstName = "Ada"
    )
}
