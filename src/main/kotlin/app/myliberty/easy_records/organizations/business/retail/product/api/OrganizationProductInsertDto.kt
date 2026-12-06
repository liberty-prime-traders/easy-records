package app.myliberty.easy_records.organizations.business.retail.product.api

import java.util.UUID

data class OrganizationProductInsertDto(
    val productName: String,
    val description: String? = null,
    val productGroupId: UUID,
    val baseUnitId: UUID,
    val tagsToAdd: Set<UUID> = emptySet()
)


data class OrganizationProductWithBarcodesInsertDto(
    val productName: String,
    val description: String? = null,
    val productGroupId: UUID,
    val baseUnitId: UUID,
    val tagsToAdd: Set<UUID> = emptySet(),
    val barcodeValues: List<String>
) {
    fun toProductInsertDto(): OrganizationProductInsertDto = OrganizationProductInsertDto(
        productName = productName,
        description = description,
        productGroupId = productGroupId,
        baseUnitId = baseUnitId,
        tagsToAdd = tagsToAdd
    )
}
