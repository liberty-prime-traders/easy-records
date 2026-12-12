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
    fun toEntity(dto: TaxRateInsertDto, orgTaxTypeCategoryId: UUID?): TaxRateEntity

    fun toDomainDto(taxRateEntity: TaxRateEntity): TaxRateDto

    fun toEntity(taxRateDto: TaxRateDto): TaxRateEntity

    fun toResponseDto(
        taxRateDto: TaxRateDto,
        taxCategory: TaxCategory?,
        taxLabel: String?,
        parentIsActive: Boolean
    ): TaxRateResponseDto = TaxRateResponseDto(
        id = taxRateDto.id,
        referenceNumber = taxRateDto.referenceNumber,
        createdOn = taxRateDto.createdOn,
        orgJurisdictionTaxTypeId = taxRateDto.orgJurisdictionTaxTypeId,
        taxCategory = taxCategory,
        taxLabel = taxLabel,
        name = taxRateDto.name,
        ratePercentage = taxRateDto.ratePercentage,
        rateFlatAmount = taxRateDto.rateFlatAmount,
        startDate = taxRateDto.startDate,
        endDate = taxRateDto.endDate,
        parentIsActive = parentIsActive
    )
}
