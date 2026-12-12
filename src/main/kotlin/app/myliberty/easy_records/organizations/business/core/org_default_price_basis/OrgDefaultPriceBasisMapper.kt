package app.myliberty.easy_records.organizations.business.core.org_default_price_basis

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.OrgDefaultPriceBasisDto
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.OrgDefaultPriceBasisInsertDto
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper
import org.mapstruct.Mapping

@Mapper(config = LibertyMapperConfig::class)
interface OrgDefaultPriceBasisMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdById", ignore = true)
    @Mapping(target = "createdOn", ignore = true)
    @Mapping(target = "referenceNumber", ignore = true)
    @Mapping(target = "endDate", ignore = true)
    fun toEntity(insertDto: OrgDefaultPriceBasisInsertDto): OrgDefaultPriceBasisEntity

    fun toDto(entity: OrgDefaultPriceBasisEntity): OrgDefaultPriceBasisDto
}
