package app.myliberty.easy_records.util.annotations.interceptors

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.rest.endpoints.core.ExpenseEndpoint
import app.myliberty.easy_records.locations.rest.endpoints.retail.LocationProductEndpoint
import app.myliberty.easy_records.locations.rest.endpoints.retail.SaleEndpoint
import app.myliberty.easy_records.organizations.business.core.location.api.LocationType
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.platform.business.organization.api.OrganizationBusinessType
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.TenantMissingHeaderException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.springframework.web.method.HandlerMethod
import java.util.UUID

class EndpointAccessInterceptorTest {

    private val endpointAccessInterceptor = EndpointAccessInterceptor()
    private val httpServletRequest = mock(HttpServletRequest::class.java)
    private val httpServletResponse = mock(HttpServletResponse::class.java)

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    @Test
    fun `a store is refused a selling endpoint before the handler runs`() {
        actAt(LocationType.STORE)

        val libertyGenericException = assertThrows<LibertyGenericException> {
            preHandle(SaleEndpoint::class.java, "fetchRecent")
        }

        assertEquals("Selling is not available at this location", libertyGenericException.message)
    }

    @Test
    fun `a shop passes a selling endpoint`() {
        actAt(LocationType.SHOP)

        assertTrue(preHandle(SaleEndpoint::class.java, "fetchRecent"))
    }

    // The selling gate sits on one method only: the rest of the retail endpoint stays open to a store.
    @Test
    fun `a store keeps the retail endpoints that do not sell`() {
        actAt(LocationType.STORE)

        assertTrue(preHandle(LocationProductEndpoint::class.java, "searchAvailable"))
        assertThrows<LibertyGenericException> { preHandle(LocationProductEndpoint::class.java, "searchForSale") }
    }

    @Test
    fun `a rental organization is refused every retail endpoint without an annotation`() {
        actInOrganizationOf(OrganizationBusinessType.RENTAL)

        val libertyGenericException = assertThrows<LibertyGenericException> {
            preHandle(LocationProductEndpoint::class.java, "searchAvailable")
        }

        assertEquals("Retail is not available for this organization", libertyGenericException.message)
    }

    @Test
    fun `a core endpoint is open to an organization of any business type`() {
        actInOrganizationOf(OrganizationBusinessType.RENTAL)

        assertTrue(preHandle(ExpenseEndpoint::class.java, "createStandalone"))
    }

    @Test
    fun `a gated endpoint called without an organization asks for the organization header`() {
        assertThrows<TenantMissingHeaderException> { preHandle(SaleEndpoint::class.java, "fetchRecent") }
    }

    private fun actAt(locationType: LocationType) {
        SessionContextProvider.setSession(
            SessionContext(
                organization = organizationSession(locationType.businessType),
                location = LocationSession(
                    id = UUID.randomUUID(),
                    schemaName = "loc-1",
                    capabilities = locationType.capabilities,
                )
            )
        )
    }

    private fun actInOrganizationOf(businessType: OrganizationBusinessType) {
        SessionContextProvider.setSession(
            SessionContext(
                organization = organizationSession(businessType),
                location = LocationSession(id = UUID.randomUUID(), schemaName = "loc-1"),
            )
        )
    }

    private fun organizationSession(businessType: OrganizationBusinessType) =
        OrgSession(id = UUID.randomUUID(), schemaName = "org-a", businessType = businessType)

    private fun preHandle(endpointType: Class<*>, methodName: String): Boolean {
        val method = endpointType.methods.first { it.name == methodName }
        val handlerMethod = HandlerMethod(mock(endpointType), method)
        return endpointAccessInterceptor.preHandle(httpServletRequest, httpServletResponse, handlerMethod)
    }
}
