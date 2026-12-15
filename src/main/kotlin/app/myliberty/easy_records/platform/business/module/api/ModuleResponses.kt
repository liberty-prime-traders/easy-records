package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cross_tier.core.module.RemovalPolicy
import java.time.OffsetDateTime
import java.util.UUID

enum class ModuleStatus { ACTIVE, INACTIVE, NEVER_ACTIVATED }

data class ModuleRequirementResponse(val key: Module, val name: String, val active: Boolean)

data class ModuleDependentResponse(
    val key: Module,
    val name: String,
    val locationId: UUID?,
    val locationName: String?,
)

data class ModuleGrantPeriodResponse(
    val grantedAt: OffsetDateTime,
    val grantedBy: String,
    val revokedAt: OffsetDateTime?,
    val revokedBy: String?,
)

data class ModuleStatusResponse(
    val key: Module,
    val name: String,
    val description: String,
    val removal: RemovalPolicy,
    val status: ModuleStatus,
    val lastChangedAt: OffsetDateTime?,
    val lastChangedBy: String?,
    val canActivate: Boolean,
    val canDeactivate: Boolean,
    val blockedReason: String?,
    val requires: List<ModuleRequirementResponse>,
    val requiredBy: List<ModuleDependentResponse>,
    val history: List<ModuleGrantPeriodResponse>,
) {
    val id: Module get() = key
}

data class ModuleSummaryResponse(val key: Module, val name: String)

data class LocationModulesResponse(
    val locationId: UUID,
    val modules: List<ModuleStatusResponse>,
    val organizationModules: List<ModuleSummaryResponse>,
) {
    val id: UUID get() = locationId
}

data class ModuleDeactivationCheckResponse(val canDeactivate: Boolean, val blockedReason: String?)

data class HeldModulesResponse(
    val organization: Map<Module, Boolean>,
    val locations: Map<UUID, Map<Module, Boolean>>,
)
