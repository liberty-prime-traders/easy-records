package app.myliberty.easy_records.organizations.business.retail.product.api

import java.util.UUID

data class OrganizationProductReference(
    val id: UUID,
    val productName: String,
    val referenceNumber: String
)
