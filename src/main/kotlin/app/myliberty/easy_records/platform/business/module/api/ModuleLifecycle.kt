package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.cross_tier.core.module.Module

interface ModuleLifecycle {
    val module: Module

    fun onActivate() {}

    fun checkRemovable() {}
}
