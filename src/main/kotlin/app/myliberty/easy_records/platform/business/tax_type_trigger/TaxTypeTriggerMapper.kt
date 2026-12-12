package app.myliberty.easy_records.platform.business.tax_type_trigger

import app.myliberty.easy_records.platform.business.tax_type_trigger.api.TaxTypeTriggerDto
import app.myliberty.easy_records.platform.business.tax_type_trigger.api.TaxTypeTriggerInsertDto
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper
import org.mapstruct.Mapping

@Mapper(config = LibertyMapperConfig::class)
interface TaxTypeTriggerMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdById", ignore = true)
    @Mapping(target = "createdOn", ignore = true)
    @Mapping(target = "referenceNumber", ignore = true)
    fun toEntity(insertDto: TaxTypeTriggerInsertDto): TaxTypeTriggerEntity

    fun toDto(entity: TaxTypeTriggerEntity): TaxTypeTriggerDto
}
