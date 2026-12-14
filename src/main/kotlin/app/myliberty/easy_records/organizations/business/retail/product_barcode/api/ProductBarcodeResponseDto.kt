package app.myliberty.easy_records.organizations.business.retail.product_barcode.api

import java.time.OffsetDateTime
import java.util.UUID

data class ProductBarcodeResponseDto(
    val id: UUID,
    val orgProductId: UUID,
    val barcodeValue: String,
    val barcodeType: BarcodeType,
    val createdOn: OffsetDateTime,
    val endOn: OffsetDateTime? = null
)
