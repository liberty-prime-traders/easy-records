package app.myliberty.easy_records.util.annotations.interceptors

import app.myliberty.easy_records.platform.business.organization.api.OrganizationBusinessType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class EndpointBusinessTypesTest {

    private val locationEndpointsPackage = "app.myliberty.easy_records.locations.rest.endpoints"
    private val organizationEndpointsPackage = "app.myliberty.easy_records.organizations.rest.endpoints"

    @Test
    fun `a retail endpoint package belongs to the retail business in both tiers`() {
        assertEquals(OrganizationBusinessType.RETAIL, EndpointBusinessTypes.of("$locationEndpointsPackage.retail"))
        assertEquals(OrganizationBusinessType.RETAIL, EndpointBusinessTypes.of("$organizationEndpointsPackage.retail"))
    }

    @Test
    fun `a sub package of a listed package belongs to the same business type`() {
        assertEquals(OrganizationBusinessType.RENTAL, EndpointBusinessTypes.of("$locationEndpointsPackage.rental.fleet"))
    }

    @Test
    fun `core and packages outside the endpoint tiers carry no business type`() {
        assertNull(EndpointBusinessTypes.of("$locationEndpointsPackage.core"))
        assertNull(EndpointBusinessTypes.of("$organizationEndpointsPackage.core"))
        assertNull(EndpointBusinessTypes.of("app.myliberty.easy_records.platform.rest.controllers"))
    }

    // An undeclared product must stop the request, not let its endpoints through ungated.
    @Test
    fun `an endpoints package no business type lists fails loudly`() {
        assertThrows<IllegalStateException> { EndpointBusinessTypes.of("$locationEndpointsPackage.billing") }
    }
}
