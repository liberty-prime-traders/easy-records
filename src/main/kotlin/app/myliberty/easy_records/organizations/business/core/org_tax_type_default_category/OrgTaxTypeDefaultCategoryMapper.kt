package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category

import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryMessages
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.DefaultCategoryStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryResponseDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper
import java.time.LocalDate

@Mapper(config = LibertyMapperConfig::class)
interface OrgTaxTypeDefaultCategoryMapper {

    fun toResponseDto(
        orgTaxTypeDefaultCategoryEntity: OrgTaxTypeDefaultCategoryEntity,
        taxCategory: TaxCategory,
        today: LocalDate,
        rateIsMissing: Boolean
    ): OrgTaxTypeDefaultCategoryResponseDto = OrgTaxTypeDefaultCategoryResponseDto(
        id = requireNotNull(orgTaxTypeDefaultCategoryEntity.id),
        orgJurisdictionTaxTypeId = orgTaxTypeDefaultCategoryEntity.orgJurisdictionTaxTypeId,
        taxCategory = taxCategory,
        taxCategoryLabel = TaxCategoryMessages.label(taxCategory),
        status = DefaultCategoryStatus.of(orgTaxTypeDefaultCategoryEntity.startDate, orgTaxTypeDefaultCategoryEntity.endDate, today),
        rateIsMissing = rateIsMissing,
        startDate = orgTaxTypeDefaultCategoryEntity.startDate,
        endDate = orgTaxTypeDefaultCategoryEntity.endDate
    )
}
