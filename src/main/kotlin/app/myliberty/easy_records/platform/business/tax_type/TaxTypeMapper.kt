package app.myliberty.easy_records.platform.business.tax_type

import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeResponseDto
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper

@Mapper(config = LibertyMapperConfig::class)
interface TaxTypeMapper {

    fun toDomainDto(taxTypeEntity: TaxTypeEntity): TaxTypeDto

    fun toResponseDto(dto: TaxTypeDto): TaxTypeResponseDto
}
