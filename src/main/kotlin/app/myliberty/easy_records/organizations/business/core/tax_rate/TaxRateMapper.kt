package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateInsertDto
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateResponseDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import java.util.UUID

@Mapper(config = LibertyMapperConfig::class)
interface TaxRateMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdById", ignore = true)
    @Mapping(target = "createdOn", ignore = true)
    @Mapping(target = "referenceNumber", ignore = true)
    @Mapping(target = "orgTaxTypeCategoryId", source = "orgTaxTypeCategoryId")
    fun toEntity(taxRateInsertDto: TaxRateInsertDto, orgTaxTypeCategoryId: UUID?): TaxRateEntity

    fun toDomainDto(taxRateEntity: TaxRateEntity): TaxRateDto

    fun toEntity(taxRateDto: TaxRateDto): TaxRateEntity

    @Mapping(target = "taxCategory", ignore = true)
    @Mapping(target = "taxLabel", ignore = true)
    @Mapping(target = "parentIsActive", ignore = true)
    fun toResponseDtoBase(taxRateDto: TaxRateDto): TaxRateResponseDto

    fun toResponseDto(
        taxRateDto: TaxRateDto,
        taxCategory: TaxCategory?,
        taxLabel: String?,
        parentIsActive: Boolean
    ): TaxRateResponseDto =
        toResponseDtoBase(taxRateDto)
            .copy(taxCategory = taxCategory, taxLabel = taxLabel, parentIsActive = parentIsActive)
}
