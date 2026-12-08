package app.myliberty.easy_records.organizations.business.retail.product_barcode

import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeResponseDto
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper
import org.mapstruct.Mapping

@Mapper(config = LibertyMapperConfig::class)
interface ProductBarcodeMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdById", ignore = true)
    @Mapping(target = "createdOn", ignore = true)
    @Mapping(target = "referenceNumber", ignore = true)
    @Mapping(target = "endOn", ignore = true)
    fun toEntity(productBarcodeInsertDto: ProductBarcodeInsertDto): ProductBarcodeEntity

    fun toResponseDto(productBarcodeEntity: ProductBarcodeEntity): ProductBarcodeResponseDto
}
