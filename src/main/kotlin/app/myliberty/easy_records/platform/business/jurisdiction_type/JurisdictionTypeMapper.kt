package app.myliberty.easy_records.platform.business.jurisdiction_type

import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeDto
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeResponseDto
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper

@Mapper(config = LibertyMapperConfig::class)
interface JurisdictionTypeMapper {

    fun toDomainDto(jurisdictionTypeEntity: JurisdictionTypeEntity): JurisdictionTypeDto

    fun toResponseDto(dto: JurisdictionTypeDto): JurisdictionTypeResponseDto
}
