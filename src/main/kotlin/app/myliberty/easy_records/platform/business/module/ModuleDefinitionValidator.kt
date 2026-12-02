package app.myliberty.easy_records.platform.business.module

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cross_tier.core.module.ModuleScope
import app.myliberty.easy_records.cross_tier.core.module.RemovalPolicy
import app.myliberty.easy_records.cross_tier.core.module.SignupTemplate
import app.myliberty.easy_records.organizations.business.core.location.api.LocationType
import app.myliberty.easy_records.platform.business.module.api.ModuleLifecycle
import jakarta.annotation.PostConstruct
import org.springframework.stereotype.Component

@Component
class ModuleDefinitionValidator(private val moduleLifecycles: List<ModuleLifecycle>) {

    @PostConstruct
    fun validateOnStartup() {
        val violations = violations(moduleLifecycles.map { it.module })
        check(violations.isEmpty()) { "Invalid module definitions:\n" + violations.joinToString("\n") }
    }

    companion object {

        fun violations(modulesWithLifecycle: List<Module>): List<String> =
            moduleViolations(modulesWithLifecycle) + templateViolations() + locationTypeViolations()

        private fun moduleViolations(modulesWithLifecycle: List<Module>): List<String> = buildList {
            Module.entries.forEach { module ->
                module.requires.filter { it.ordinal >= module.ordinal }
                    .forEach { add("$module requires $it, which is not declared above it") }
                val isOrganizationModule = module.scope == ModuleScope.ORGANIZATION
                module.requires.filter { isOrganizationModule && it.scope != ModuleScope.ORGANIZATION }
                    .forEach { add("Organization module $module requires location module $it") }
            }
            modulesWithLifecycle.groupingBy { it }.eachCount().filterValues { it > 1 }
                .forEach { (module, _) -> add("$module has more than one lifecycle") }
            Module.entries.filter { it.removal == RemovalPolicy.GUARDED && it !in modulesWithLifecycle }
                .forEach { add("Guarded module $it has no lifecycle to check removal") }
        }

        private fun templateViolations(): List<String> = buildList {
            SignupTemplate.entries.forEach { template ->
                template.defaultModules.filter { it.scope != ModuleScope.ORGANIZATION }
                    .forEach { add("Template $template defaults to location module $it") }
                template.defaultModules.flatMap { it.requires }.filter { it !in template.defaultModules }
                    .forEach { add("Template $template lacks $it, which one of its modules requires") }
            }
        }

        private fun locationTypeViolations(): List<String> = buildList {
            LocationType.entries.forEach { locationType ->
                val modulesHeldAtCreation = withRequirements(locationType.requires)
                locationType.requires.filter { it.scope != ModuleScope.ORGANIZATION }
                    .forEach { add("Location type $locationType requires location module $it") }
                locationType.allowedModules.filter { it.scope != ModuleScope.LOCATION }
                    .forEach { add("Location type $locationType allows organization module $it") }
                locationType.defaultModules.filter { it !in locationType.allowedModules }
                    .forEach { add("Location type $locationType defaults to $it, which it does not allow") }
                locationType.defaultModules.flatMap { it.requires }.filter { it !in modulesHeldAtCreation }
                    .forEach { add("Location type $locationType defaults to a module needing $it, which it lacks") }
            }
        }

        private fun withRequirements(modules: Set<Module>): Set<Module> {
            val closure = modules.toMutableSet()
            var grew = true
            while (grew) {
                grew = closure.addAll(closure.flatMap { it.requires })
            }
            return closure
        }
    }
}
