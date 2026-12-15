package app.myliberty.easy_records.organizations.rest.endpoints.core

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.platform.business.module.api.HeldModulesResponse
import app.myliberty.easy_records.platform.business.module.api.LocationModulesResponse
import app.myliberty.easy_records.platform.business.module.api.ModuleDeactivationCheckResponse
import app.myliberty.easy_records.platform.business.module.api.ModuleManagementService
import app.myliberty.easy_records.platform.business.module.api.ModuleStateFetcher
import app.myliberty.easy_records.platform.business.module.api.ModuleStatusResponse
import app.myliberty.easy_records.util.annotations.CoreEndpoint
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@CoreEndpoint
@RestController
@RequestMapping("secured/modules")
class ModuleEndpoint(
    private val moduleStateFetcher: ModuleStateFetcher,
    private val moduleManagementService: ModuleManagementService,
) {

    @GetMapping
    @PreAuthorize("@esrPermissions.isOrganizationMember()")
    fun getOrganizationModules(): List<ModuleStatusResponse> =
        moduleStateFetcher.getOrganizationModules()

    @GetMapping("held")
    @PreAuthorize("@esrPermissions.isOrganizationMember()")
    fun getHeldModules(): HeldModulesResponse = moduleStateFetcher.getHeldModules()

    @GetMapping("locations/{locationId}")
    @PreAuthorize("@esrPermissions.isOrganizationMember()")
    fun getLocationModules(@PathVariable locationId: UUID): LocationModulesResponse =
        moduleStateFetcher.getLocationModules(locationId)

    @GetMapping("{module}/deactivation-check")
    @PreAuthorize("@esrPermissions.isOrganizationAdmin()")
    fun checkOrganizationDeactivation(@PathVariable module: Module): ModuleDeactivationCheckResponse =
        moduleStateFetcher.checkDeactivation(module, null)

    @GetMapping("locations/{locationId}/{module}/deactivation-check")
    @PreAuthorize("@esrPermissions.isOrganizationAdmin()")
    fun checkLocationDeactivation(
        @PathVariable locationId: UUID,
        @PathVariable module: Module,
    ): ModuleDeactivationCheckResponse = moduleStateFetcher.checkDeactivation(module, locationId)

    @PostMapping("{module}/activate")
    @PreAuthorize("@esrPermissions.isOrganizationAdmin()")
    fun activateOrganizationModule(@PathVariable module: Module): List<ModuleStatusResponse> =
        moduleManagementService.activateOrganizationModule(module)

    @PostMapping("locations/{locationId}/{module}/activate")
    @PreAuthorize("@esrPermissions.isOrganizationAdmin()")
    fun activateLocationModule(
        @PathVariable locationId: UUID,
        @PathVariable module: Module,
    ): LocationModulesResponse = moduleManagementService.activateLocationModule(locationId, module)

    @PostMapping("{module}/deactivate")
    @PreAuthorize("@esrPermissions.isOrganizationAdmin()")
    fun deactivateOrganizationModule(@PathVariable module: Module): List<ModuleStatusResponse> =
        moduleManagementService.deactivateOrganizationModule(module)

    @PostMapping("locations/{locationId}/{module}/deactivate")
    @PreAuthorize("@esrPermissions.isOrganizationAdmin()")
    fun deactivateLocationModule(
        @PathVariable locationId: UUID,
        @PathVariable module: Module,
    ): LocationModulesResponse = moduleManagementService.deactivateLocationModule(locationId, module)
}
