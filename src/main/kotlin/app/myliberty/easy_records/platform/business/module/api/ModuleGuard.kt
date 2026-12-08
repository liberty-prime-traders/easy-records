package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import org.springframework.stereotype.Component

@Component
class ModuleGuard(private val moduleResolver: ModuleResolver) {

    fun requireGranted(requiredModule: Module) {
        if (!moduleResolver.holds(requiredModule)) throw ModuleNotGrantedException(listOf(requiredModule))
    }
}
