package app.myliberty.easy_records.organizations.business.core.location

import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.core.location.api.LocationInsertDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationType
import app.myliberty.easy_records.organizations.business.core.location.api.LocationUpdateDto
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.platform.business.module.api.ModuleResolver
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import java.util.Optional
import java.util.UUID

class LocationValidatorTest {

    private val locationCache: LocationCache = mock(LocationCache::class.java)
    private val moduleResolver: ModuleResolver = mock(ModuleResolver::class.java)
    private val locationValidator = LocationValidator(locationCache, moduleResolver)

    @Test
    fun `an update that leaves the name out passes validation without a name check`() {
        val locationUpdateDto = LocationUpdateDto(description = Optional.of("Back room"))

        assertDoesNotThrow { locationValidator.validateLocationUpdate(locationUpdateDto) }
    }

    @Test
    fun `an explicit null name is rejected as a missing name`() {
        val locationUpdateDto = LocationUpdateDto(name = Optional.empty())

        val exception = assertThrows(LibertyGenericException::class.java) {
            locationValidator.validateLocationUpdate(locationUpdateDto)
        }

        assertEquals(LocationValidator.NAME_IS_REQUIRED, exception.message)
    }

    @Test
    fun `a blank name is rejected as a missing name`() {
        val locationUpdateDto = LocationUpdateDto(name = Optional.of("   "))

        val exception = assertThrows(LibertyGenericException::class.java) {
            locationValidator.validateLocationUpdate(locationUpdateDto)
        }

        assertEquals(LocationValidator.NAME_IS_REQUIRED, exception.message)
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    @Test
    fun `a location type whose required modules the organization lacks is rejected`() {
        actInOrganizationHolding(emptySet())

        val exception = assertThrows(LibertyGenericException::class.java) {
            locationValidator.validateLocationInsert(
                LocationInsertDto(locationType = LocationType.SHOP, name = "Depot")
            )
        }

        assertEquals("A shop location requires Inventory Management", exception.message)
    }

    @Test
    fun `a location type whose required modules the organization holds passes`() {
        actInOrganizationHolding(setOf(Module.ACCOUNTING, Module.INVENTORY_MANAGEMENT))

        assertDoesNotThrow {
            locationValidator.validateLocationInsert(
                LocationInsertDto(locationType = LocationType.STORE, name = "Depot")
            )
        }
    }

    private fun actInOrganizationHolding(modules: Set<Module>) {
        val organizationId = UUID.randomUUID()
        SessionContextProvider.setSession(SessionContext(organization = OrgSession(organizationId, "org-a")))
        `when`(moduleResolver.organizationModules(organizationId)).thenReturn(modules)
    }
}
