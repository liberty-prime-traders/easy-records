package app.myliberty.easy_records.organizations.business.core.location.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.platform.business.organization.api.OrganizationBusinessType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LocationTypeModulesTest {

    @Test
    fun `a shop in a retail organization can sell`() {
        assertEquals(
            setOf(Module.RETAIL, Module.SELLING),
            LocationType.SHOP.modulesIn(OrganizationBusinessType.RETAIL)
        )
    }

    @Test
    fun `a store in a retail organization runs retail but cannot sell`() {
        assertEquals(setOf(Module.RETAIL), LocationType.STORE.modulesIn(OrganizationBusinessType.RETAIL))
    }

    // Selling never outlives its business: the capability disappears with it.
    @Test
    fun `a location of another business than the organization gets no modules`() {
        assertEquals(emptySet<Module>(), LocationType.SHOP.modulesIn(OrganizationBusinessType.RENTAL))
    }

    @Test
    fun `an organization without a business type gets no modules`() {
        assertEquals(emptySet<Module>(), LocationType.SHOP.modulesIn(null))
    }
}
