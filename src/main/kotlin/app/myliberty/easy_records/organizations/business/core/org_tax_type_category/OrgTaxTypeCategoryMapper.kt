package app.myliberty.easy_records.organizations.business.core.org_tax_type_category

import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryDto
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper

@Mapper(config = LibertyMapperConfig::class)
interface OrgTaxTypeCategoryMapper {

    fun toDto(entity: OrgTaxTypeCategoryEntity): OrgTaxTypeCategoryDto
}
