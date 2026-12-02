package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class ModuleManagementService(
    private val moduleGrantService: ModuleGrantService,
    private val moduleStateFetcher: ModuleStateFetcher,
    private val locationService: LocationService,
) {

    fun activateOrganizationModule(module: Module): List<ModuleStatusResponse> {
        moduleGrantService.activateOrganizationModule(SessionContextProvider.getOrganizationId(), module)
        return moduleStateFetcher.getOrganizationModules()
    }

    fun deactivateOrganizationModule(module: Module): List<ModuleStatusResponse> {
        moduleGrantService.deactivateOrganizationModule(SessionContextProvider.getOrganizationId(), module)
        return moduleStateFetcher.getOrganizationModules()
    }

    fun activateLocationModule(locationId: UUID, module: Module): LocationModulesResponse {
        val allowedModules = locationService.getById(locationId).locationType.allowedModules
        val organizationId = SessionContextProvider.getOrganizationId()
        moduleGrantService.activateLocationModule(organizationId, locationId, module, allowedModules)
        return moduleStateFetcher.getLocationModules(locationId)
    }

    fun deactivateLocationModule(locationId: UUID, module: Module): LocationModulesResponse {
        locationService.getById(locationId)
        moduleGrantService.deactivateLocationModule(SessionContextProvider.getOrganizationId(), locationId, module)
        return moduleStateFetcher.getLocationModules(locationId)
    }
}
