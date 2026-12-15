package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cross_tier.core.module.ModuleScope
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.platform.business.sysuser.api.SysUserService
import org.springframework.stereotype.Service
import java.time.OffsetDateTime
import java.util.UUID

@Service
class ModuleStateFetcher(
    private val moduleGrantService: ModuleGrantService,
    private val moduleResolver: ModuleResolver,
    private val locationService: LocationService,
    private val sysUserService: SysUserService,
) {

    fun getOrganizationModules(): List<ModuleStatusResponse> {
        val organizationId = SessionContextProvider.getOrganizationId()
        return Module.entries.filter { it.scope == ModuleScope.ORGANIZATION }
            .map { statusOf(organizationId, null, it, allowedModules = null) }
    }

    fun getLocationModules(locationId: UUID): LocationModulesResponse {
        val organizationId = SessionContextProvider.getOrganizationId()
        val allowedModules = locationService.getById(locationId).locationType.allowedModules
        val organizationModules = moduleResolver.organizationModules(organizationId).sortedBy { it.ordinal }
        return LocationModulesResponse(
            locationId = locationId,
            modules = Module.entries.filter { it.scope == ModuleScope.LOCATION }
                .map { statusOf(organizationId, locationId, it, allowedModules) },
            organizationModules = organizationModules.map { ModuleSummaryResponse(it, it.label) },
        )
    }

    fun getHeldModules(): HeldModulesResponse {
        val organizationId = SessionContextProvider.getOrganizationId()
        val organizationModules = moduleResolver.organizationModules(organizationId)
        return HeldModulesResponse(
            organization = heldByScope(ModuleScope.ORGANIZATION, organizationModules),
            locations = locationService.getAllLocationDtos().associate { location ->
                val locationModules = moduleResolver.locationModules(organizationId, location.id)
                location.id to heldByScope(ModuleScope.LOCATION, locationModules)
            },
        )
    }

    private fun heldByScope(moduleScope: ModuleScope, heldModules: Set<Module>): Map<Module, Boolean> =
        Module.entries.filter { it.scope == moduleScope }.associateWith { module -> module in heldModules }

    fun checkDeactivation(module: Module, locationId: UUID?): ModuleDeactivationCheckResponse {
        val organizationId = SessionContextProvider.getOrganizationId()
        val blockedReason = moduleGrantService.blockedDeactivationReason(
            organizationId, requireLocationIfScoped(module, locationId), module
        )
        return ModuleDeactivationCheckResponse(canDeactivate = blockedReason == null, blockedReason = blockedReason)
    }

    private fun requireLocationIfScoped(module: Module, locationId: UUID?): UUID? {
        if (module.scope == ModuleScope.ORGANIZATION) return null
        val scopedLocationId = locationId ?: throw ModuleRuleException("${module.label} needs a location")
        locationService.getById(scopedLocationId)
        return scopedLocationId
    }

    private fun statusOf(
        organizationId: UUID,
        locationId: UUID?,
        module: Module,
        allowedModules: Set<Module>?,
    ): ModuleStatusResponse {
        val grantPeriods = moduleGrantService.history(organizationId)
            .filter { it.module == module && it.locationId == locationId }
        val isActive = grantPeriods.any { it.isActive }
        val blockedReason = blockedReasonOf(organizationId, locationId, module, isActive, allowedModules)
        val lastChange = grantPeriods.firstOrNull()?.let { lastChangeOf(it) }
        val heldOrganizationModules = moduleResolver.organizationModules(organizationId)
        return ModuleStatusResponse(
            key = module,
            name = module.label,
            description = module.description,
            removal = module.removal,
            status = statusOf(grantPeriods, isActive),
            lastChangedAt = lastChange?.first,
            lastChangedBy = lastChange?.second?.let { userNameOf(it) },
            canActivate = !isActive && blockedReason == null,
            canDeactivate = isActive && blockedReason == null,
            blockedReason = blockedReason,
            requires = module.requires.map { ModuleRequirementResponse(it, it.label, it in heldOrganizationModules) },
            requiredBy = dependentsOf(organizationId, module),
            history = grantPeriods.map { toPeriodResponse(it) },
        )
    }

    private fun statusOf(grantPeriods: List<ModuleGrant>, isActive: Boolean): ModuleStatus = when {
        isActive -> ModuleStatus.ACTIVE
        grantPeriods.isEmpty() -> ModuleStatus.NEVER_ACTIVATED
        else -> ModuleStatus.INACTIVE
    }

    private fun blockedReasonOf(
        organizationId: UUID,
        locationId: UUID?,
        module: Module,
        isActive: Boolean,
        allowedModules: Set<Module>?,
    ): String? {
        if (isActive) return moduleGrantService.blockedDeactivationReason(organizationId, locationId, module)
        val notAllowedForLocationType = allowedModules != null && module !in allowedModules
        if (notAllowedForLocationType) return "${module.label} cannot be activated for this type of location"
        return moduleGrantService.blockedActivationReason(organizationId, locationId, module)
    }

    private fun lastChangeOf(moduleGrant: ModuleGrant): Pair<OffsetDateTime, UUID> {
        val revokedAt = moduleGrant.revokedAt
        val revokedBy = moduleGrant.revokedBy
        if (revokedAt != null && revokedBy != null) return revokedAt to revokedBy
        return moduleGrant.createdOn to moduleGrant.createdById
    }

    private fun toPeriodResponse(moduleGrant: ModuleGrant) = ModuleGrantPeriodResponse(
        grantedAt = moduleGrant.createdOn,
        grantedBy = userNameOf(moduleGrant.createdById),
        revokedAt = moduleGrant.revokedAt,
        revokedBy = moduleGrant.revokedBy?.let { userNameOf(it) },
    )

    private fun dependentsOf(organizationId: UUID, module: Module): List<ModuleDependentResponse> {
        val locationNamesById = locationService.getAllLocationDtos().associate { it.id to it.name }
        return moduleResolver.grantsOf(organizationId)
            .filter { module in it.module.requires }
            .map { dependent ->
                val locationName = dependent.locationId?.let { locationNamesById.getValue(it) }
                ModuleDependentResponse(dependent.module, dependent.module.label, dependent.locationId, locationName)
            }
    }

    private fun userNameOf(userId: UUID): String = sysUserService.getUsersById().getValue(userId).fullName
}
