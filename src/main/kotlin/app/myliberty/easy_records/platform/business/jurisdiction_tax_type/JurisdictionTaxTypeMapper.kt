package app.myliberty.easy_records.platform.business.jurisdiction_tax_type

import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeDto
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper

@Mapper(config = LibertyMapperConfig::class)
interface JurisdictionTaxTypeMapper {

    fun toDomainDto(jurisdictionTaxTypeEntity: JurisdictionTaxTypeEntity): JurisdictionTaxTypeDto

}
