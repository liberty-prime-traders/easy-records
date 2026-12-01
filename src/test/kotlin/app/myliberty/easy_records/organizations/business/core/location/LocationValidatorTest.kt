package app.myliberty.easy_records.organizations.business.core.location

import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.core.location.api.LocationInsertDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationType
import app.myliberty.easy_records.organizations.business.core.location.api.LocationUpdateDto
import app.myliberty.easy_records.platform.business.organization.api.OrganizationBusinessType
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import java.util.Optional
import java.util.UUID

class LocationValidatorTest {

    private val locationCache: LocationCache = mock(LocationCache::class.java)
    private val locationValidator = LocationValidator(locationCache)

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
    fun `a location type of another business than the organization is rejected`() {
        actInOrganizationOf(OrganizationBusinessType.RENTAL)

        val exception = assertThrows(LibertyGenericException::class.java) {
            locationValidator.validateLocationInsert(LocationInsertDto(locationType = LocationType.SHOP, name = "Depot"))
        }

        assertEquals("A Retail location cannot be created in a Rental organization", exception.message)
    }

    @Test
    fun `a location type of the organization business passes`() {
        actInOrganizationOf(OrganizationBusinessType.RETAIL)

        assertDoesNotThrow {
            locationValidator.validateLocationInsert(LocationInsertDto(locationType = LocationType.STORE, name = "Depot"))
        }
    }

    private fun actInOrganizationOf(businessType: OrganizationBusinessType) {
        SessionContextProvider.setSession(
            SessionContext(organization = OrgSession(UUID.randomUUID(), "org-a", businessType = businessType))
        )
    }
}
