package app.myliberty.easy_records.platform.business.module

import app.myliberty.easy_records.platform.business.module.api.ModuleGrant
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper

@Mapper(config = LibertyMapperConfig::class)
interface ModuleGrantMapper {

    fun toDomainDto(moduleGrantEntity: ModuleGrantEntity): ModuleGrant
}
