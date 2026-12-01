package app.myliberty.easy_records.organizations.business.core.contact.api

import app.myliberty.easy_records.util.exceptions.LibertyGenericException

object ContactTypeAssertions {

    fun requireActiveSupplier(contactDto: ContactDto): ContactDto =
        requireActiveOfType(contactDto, ContactType.SUPPLIER)

    fun requireActiveCustomer(contactDto: ContactDto): ContactDto =
        requireActiveOfType(contactDto, ContactType.CUSTOMER)

    fun requireActiveLender(contactDto: ContactDto): ContactDto =
        requireActiveOfType(contactDto, ContactType.LENDER)

    private fun requireActiveOfType(contactDto: ContactDto, requiredContactType: ContactType): ContactDto {
        val displayName = contactDto.identity.displayName
        if (contactDto.status != ContactStatus.ACTIVE) {
            throw LibertyGenericException("Contact $displayName is not active")
        }
        if (requiredContactType !in contactDto.contactTypes) {
            throw LibertyGenericException("Contact $displayName is not a ${requiredContactType.name.lowercase()}")
        }
        return contactDto
    }
}
