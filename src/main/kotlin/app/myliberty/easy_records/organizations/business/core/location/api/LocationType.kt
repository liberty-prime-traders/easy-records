package app.myliberty.easy_records.organizations.business.core.location.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.util.enums.HasCode

enum class LocationType(
    override val code: String,
    val requires: Set<Module>,
    val allowedModules: Set<Module>,
    val defaultModules: Set<Module>,
) : HasCode {
    SHOP("SHP", setOf(Module.INVENTORY_MANAGEMENT), setOf(Module.SALES), setOf(Module.SALES)),
    STORE("STR", setOf(Module.INVENTORY_MANAGEMENT), emptySet(), emptySet());
}
