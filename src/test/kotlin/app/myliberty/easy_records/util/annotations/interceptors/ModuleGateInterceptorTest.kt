package app.myliberty.easy_records.util.annotations.interceptors

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.platform.business.module.api.ModuleNotGrantedBody
import app.myliberty.easy_records.platform.business.module.api.ModuleNotGrantedException
import app.myliberty.easy_records.platform.business.module.api.ModuleResolver
import app.myliberty.easy_records.util.annotations.CoreEndpoint
import app.myliberty.easy_records.util.annotations.RequiresModule
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.springframework.http.HttpStatus
import org.springframework.web.method.HandlerMethod

class ModuleGateInterceptorTest {

    private val heldModules = mutableSetOf<Module>()

    private val moduleResolver = mock(ModuleResolver::class.java).also { resolver ->
        Module.entries.forEach { module ->
            `when`(resolver.holds(module)).thenAnswer { module in heldModules }
        }
    }

    private val moduleGateInterceptor = ModuleGateInterceptor(moduleResolver)

    @RequiresModule(Module.INVENTORY_MANAGEMENT)
    class InventoryController {
        fun plain() {}

        @RequiresModule(Module.SALES)
        fun selling() {}
    }

    @RequiresModule(anyOf = [Module.SALES, Module.INVENTORY_MANAGEMENT])
    class EitherController {
        fun plain() {}
    }

    @RequiresModule(Module.ACCOUNTING, anyOf = [Module.TAXES, Module.LOANS])
    class RequiredAndEitherController {
        fun plain() {}
    }

    @CoreEndpoint
    class OpenController {
        fun plain() {}
    }

    private fun enter(controller: Any, methodName: String): Boolean = moduleGateInterceptor.preHandle(
        mock(HttpServletRequest::class.java),
        mock(HttpServletResponse::class.java),
        HandlerMethod(controller, controller.javaClass.getMethod(methodName)),
    )

    @Test
    fun `a core endpoint is open without any module`() {
        assertTrue(enter(OpenController(), "plain"))
    }

    @Test
    fun `a gated endpoint is refused with 403 and the missing module keys`() {
        val exception = assertThrows(ModuleNotGrantedException::class.java) { enter(InventoryController(), "plain") }

        assertEquals(HttpStatus.FORBIDDEN, exception.statusCode)
        assertEquals(ModuleNotGrantedBody("MODULE_NOT_GRANTED", listOf("INVENTORY_MANAGEMENT")), exception.payload)
    }

    @Test
    fun `a method gate cannot loosen the class gate`() {
        heldModules.add(Module.SALES)

        val exception = assertThrows(ModuleNotGrantedException::class.java) { enter(InventoryController(), "selling") }

        assertEquals(listOf("INVENTORY_MANAGEMENT"), (exception.payload as ModuleNotGrantedBody).missing)
    }

    @Test
    fun `a method gate is required on top of the class gate`() {
        heldModules.add(Module.INVENTORY_MANAGEMENT)

        val exception = assertThrows(ModuleNotGrantedException::class.java) { enter(InventoryController(), "selling") }

        assertEquals(listOf("SALES"), (exception.payload as ModuleNotGrantedBody).missing)
    }

    @Test
    fun `an endpoint with every required module is served`() {
        heldModules.addAll(listOf(Module.INVENTORY_MANAGEMENT, Module.SALES))

        assertTrue(enter(InventoryController(), "selling"))
    }

    @Test
    fun `an anyOf gate is served when one listed module is held`() {
        heldModules.add(Module.INVENTORY_MANAGEMENT)

        assertTrue(enter(EitherController(), "plain"))
    }

    @Test
    fun `an anyOf gate is refused when none is held`() {
        val exception = assertThrows(ModuleNotGrantedException::class.java) { enter(EitherController(), "plain") }

        assertEquals(listOf("SALES", "INVENTORY_MANAGEMENT"), (exception.payload as ModuleNotGrantedBody).missing)
    }

    @Test
    fun `a required module is still needed when one of the anyOf modules is held`() {
        heldModules.add(Module.LOANS)

        val exception = assertThrows(ModuleNotGrantedException::class.java) {
            enter(RequiredAndEitherController(), "plain")
        }

        assertEquals(listOf("ACCOUNTING"), (exception.payload as ModuleNotGrantedBody).missing)
    }

    @Test
    fun `a required module alone is refused when none of the anyOf modules is held`() {
        heldModules.add(Module.ACCOUNTING)

        assertThrows(ModuleNotGrantedException::class.java) { enter(RequiredAndEitherController(), "plain") }
    }

    @Test
    fun `the required module and one anyOf module together are served`() {
        heldModules.addAll(listOf(Module.ACCOUNTING, Module.TAXES))

        assertTrue(enter(RequiredAndEitherController(), "plain"))
    }
}
