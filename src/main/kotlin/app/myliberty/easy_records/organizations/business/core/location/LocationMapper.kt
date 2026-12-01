package app.myliberty.easy_records.organizations.business.core.location

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.core.location.api.LocationDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationInsertDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationResponseDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationType
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.platform.business.sysuser.api.CreatorFullName
import app.myliberty.easy_records.util.business.mappers.LibertyMapperConfig
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import org.mapstruct.Named

@Mapper(config = LibertyMapperConfig::class)
abstract class LocationMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdById", ignore = true)
    @Mapping(target = "createdOn", ignore = true)
    @Mapping(target = "schemaName", ignore = true)
    @Mapping(target = "referenceNumber", ignore = true)
    abstract fun toEntity(locationInsertDto: LocationInsertDto): LocationEntity

    abstract fun toDomainDto(locationEntity: LocationEntity): LocationDto

    abstract fun toEntity(locationDto: LocationDto): LocationEntity

    @Mapping(source = "createdById", target = "createdBy", qualifiedBy = [CreatorFullName::class])
    @Mapping(source = "locationType", target = "modules", qualifiedByName = [RESOLVED_MODULES])
    abstract fun toResponseDto(locationDto: LocationDto): LocationResponseDto

    @Named(RESOLVED_MODULES)
    protected fun resolvedModules(locationType: LocationType): Set<Module> =
        locationType.modulesIn(SessionContextProvider.getOrganizationBusinessTypeOrNull())

    companion object {
        const val RESOLVED_MODULES = "resolvedModules"
    }
}
