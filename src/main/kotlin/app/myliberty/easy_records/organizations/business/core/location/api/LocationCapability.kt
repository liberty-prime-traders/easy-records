package app.myliberty.easy_records.organizations.business.core.location.api

import app.myliberty.easy_records.cross_tier.core.module.Module

enum class LocationCapability(val label: String, val module: Module) {
    SELLING("Selling", Module.SELLING)
}
