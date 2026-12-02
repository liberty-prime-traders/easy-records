package app.myliberty.easy_records.platform.business.module

import app.myliberty.easy_records.cross_tier.core.module.Module
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ModuleDefinitionValidatorTest {

    private val everyGuardedModule = listOf(Module.TAXES, Module.LOANS)

    @Test
    fun `the declared modules, templates and location types are consistent`() {
        assertEquals(emptyList<String>(), ModuleDefinitionValidator.violations(everyGuardedModule))
    }

    @Test
    fun `a guarded module without a lifecycle is reported`() {
        val violations = ModuleDefinitionValidator.violations(listOf(Module.TAXES))

        assertTrue(violations.any { it.contains("LOANS") && it.contains("no lifecycle") })
    }

    @Test
    fun `two lifecycles for one module are reported`() {
        val violations = ModuleDefinitionValidator.violations(everyGuardedModule + Module.TAXES)

        assertTrue(violations.any { it.contains("TAXES has more than one lifecycle") })
    }
}
