package app.myliberty.easy_records.organizations.business.core.location

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.core.location.api.LocationInsertDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationUpdateDto
import app.myliberty.easy_records.platform.business.module.api.ModuleResolver
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.Objects

@Component
class LocationValidator(
    private val locationCache: LocationCache,
    private val moduleResolver: ModuleResolver,
) {

    companion object {
        const val NAME_IS_REQUIRED = "A location must have a name"
        const val TYPE_IS_REQUIRED = "A location must have a type"
        const val TYPE_REQUIRES_MODULES = "A %s location requires %s"
        const val NAME_ALREADY_EXISTS = "A location with the name %s already exists"
    }

    fun validateLocationInsert(locationInsertDto: LocationInsertDto) {
        val name = StringUtils.getValueOrException(locationInsertDto.name, NAME_IS_REQUIRED)
        locationCache.getAllLocations()
            .find { StringUtils.isEquivalent(it.name, locationInsertDto.name) }
            ?.let { throw LibertyGenericException(String.format(NAME_ALREADY_EXISTS, name)) }
        val locationType = locationInsertDto.locationType ?: throw LibertyGenericException(TYPE_IS_REQUIRED)
        val heldModules = moduleResolver.organizationModules(SessionContextProvider.getOrganizationId())
        val missingModules = locationType.requires - heldModules
        if (missingModules.isNotEmpty()) {
            val missingLabels = missingModules.joinToString { it.label }
            val typeName = locationType.name.lowercase()
            throw LibertyGenericException(String.format(TYPE_REQUIRES_MODULES, typeName, missingLabels))
        }
        DateTimes.validateTimezone(locationInsertDto.timezone)
    }

    fun validateLocationUpdate(locationUpdateDto: LocationUpdateDto) {
        locationUpdateDto.name?.let { providedName ->
            val name = StringUtils.getValueOrException(providedName, NAME_IS_REQUIRED)
            val locationId = SessionContextProvider.getLocationId()
            locationCache.getAllLocations()
                .find { StringUtils.isEquivalent(it.name, name) && !Objects.equals(it.id, locationId) }
                ?.let { throw LibertyGenericException(String.format(NAME_ALREADY_EXISTS, name)) }
        }
        DateTimes.validateTimezone(locationUpdateDto.timezone)
    }

}
