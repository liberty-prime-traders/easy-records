package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class ModuleGuardTest {

    private val moduleResolver = mock(ModuleResolver::class.java)
    private val moduleGuard = ModuleGuard(moduleResolver)

    @Test
    fun `a module the organization holds passes the guard`() {
        `when`(moduleResolver.holds(Module.BARCODE_SCANNING)).thenReturn(true)

        moduleGuard.requireGranted(Module.BARCODE_SCANNING)
    }

    @Test
    fun `a module the organization does not hold is refused, naming it`() {
        `when`(moduleResolver.holds(Module.BARCODE_SCANNING)).thenReturn(false)

        val exception = assertThrows(ModuleNotGrantedException::class.java) {
            moduleGuard.requireGranted(Module.BARCODE_SCANNING)
        }

        assertEquals("Requires Barcode Scanning", exception.message)
    }
}
