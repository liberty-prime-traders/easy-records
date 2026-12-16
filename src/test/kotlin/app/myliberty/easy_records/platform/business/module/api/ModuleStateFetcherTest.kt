package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cross_tier.core.module.ModuleScope
import app.myliberty.easy_records.organizations.business.core.location.api.LocationDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.organizations.business.core.location.api.LocationType
import app.myliberty.easy_records.platform.business.sysuser.api.SysUserService
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

@WithDefaultOrganizationSession
class ModuleStateFetcherTest {

    private val moduleResolver = mock(ModuleResolver::class.java)
    private val locationService = mock(LocationService::class.java)
    private val moduleStateFetcher = ModuleStateFetcher(
        moduleGrantService = mock(ModuleGrantService::class.java),
        moduleResolver = moduleResolver,
        locationService = locationService,
        sysUserService = mock(SysUserService::class.java),
    )

    private val shopLocation = locationDto(LocationType.SHOP, "LOC001")
    private val storeLocation = locationDto(LocationType.STORE, "LOC002")

    @Test
    fun `the held modules list every organization module, held or not`() {
        val organizationId = SessionContextProvider.getOrganizationId()
        `when`(moduleResolver.organizationModules(organizationId)).thenReturn(setOf(Module.ACCOUNTING))
        `when`(locationService.getAllLocationDtos()).thenReturn(emptyList())

        val heldModulesResponse = moduleStateFetcher.getHeldModules()

        val expectedOrganizationModules = modulesOfScope(ModuleScope.ORGANIZATION)
            .associateWith { module -> module == Module.ACCOUNTING }
        assertEquals(expectedOrganizationModules, heldModulesResponse.organization)
        assertEquals(emptyMap<UUID, Map<Module, Boolean>>(), heldModulesResponse.locations)
    }

    @Test
    fun `the held modules list every location with every location module, a location with no grants included`() {
        val organizationId = SessionContextProvider.getOrganizationId()
        `when`(moduleResolver.organizationModules(organizationId)).thenReturn(emptySet())
        `when`(locationService.getAllLocationDtos()).thenReturn(listOf(shopLocation, storeLocation))
        `when`(moduleResolver.locationModules(organizationId, shopLocation.id)).thenReturn(setOf(Module.SALES))
        `when`(moduleResolver.locationModules(organizationId, storeLocation.id)).thenReturn(emptySet())

        val heldModulesResponse = moduleStateFetcher.getHeldModules()

        val locationModules = modulesOfScope(ModuleScope.LOCATION)
        val expectedLocations = mapOf(
            shopLocation.id to locationModules.associateWith { module -> module == Module.SALES },
            storeLocation.id to locationModules.associateWith { false },
        )
        assertEquals(expectedLocations, heldModulesResponse.locations)
    }

    private fun modulesOfScope(moduleScope: ModuleScope): List<Module> =
        Module.entries.filter { module -> module.scope == moduleScope }

    private fun locationDto(locationType: LocationType, referenceNumber: String) = LocationDto(
        id = UUID.randomUUID(),
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.parse("2026-01-01T08:00:00Z"),
        referenceNumber = referenceNumber,
        locationType = locationType,
    )
}
