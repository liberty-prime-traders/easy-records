package app.myliberty.easy_records.cucumber.fixtures.locations.core

import app.myliberty.easy_records.configuration.session.ServiceAccountContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cucumber.fixtures.organizations.core.OrganizationAccessFixtureBuilder
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.PersistentKey
import app.myliberty.easy_records.locations.business.core.location_user.api.LocationUserService
import app.myliberty.easy_records.locations.business.core.role_assignment.api.LocationRoleAssignmentService
import app.myliberty.easy_records.organizations.business.core.location.LocationCache
import app.myliberty.easy_records.platform.business.organization.OrganizationCache
import app.myliberty.easy_records.util.enums.EsrRole
import app.myliberty.easy_records.util.enums.SchemaLevel
import app.myliberty.easy_records.util.enums.ServiceAccount
import org.springframework.stereotype.Component
import java.util.UUID

// Grants go through the services inside the location session, like OrganizationAccessFixtureBuilder does for the
// organization tier, because the reset leaves no user able to grant location access through the API.
@Component
class LocationAccessFixtureBuilder(
  private val injectContext: InjectContext,
  private val organizationCache: OrganizationCache,
  private val locationCache: LocationCache,
  private val locationUserService: LocationUserService,
  private val locationRoleAssignmentService: LocationRoleAssignmentService,
  private val organizationAccessFixtureBuilder: OrganizationAccessFixtureBuilder,
) {

  fun grantRole(userId: UUID, role: EsrRole) {
    check(role.tier == SchemaLevel.LOCATION) { "$role is not a location role" }
    inLocationSession {
      val membershipIdsByUserId = locationUserService.getActiveMembershipIds(listOf(userId))
      check(membershipIdsByUserId[userId] != null) { "User $userId has no active location membership" }
      val platformAdminUserId = organizationAccessFixtureBuilder.userIdOf(OrganizationAccessFixtureBuilder.PLATFORM_ADMIN_EMAIL)
      locationRoleAssignmentService.assignAll(membershipIdsByUserId, role, platformAdminUserId)
    }
  }

  private fun inLocationSession(block: () -> Unit) {
    val organizationId = injectContext.get(PersistentKey.ORGANIZATION)
    val locationId = injectContext.get(PersistentKey.LOCATION)
    val organization = checkNotNull(organizationCache.getAllOrganizations().find { organization -> organization.id == organizationId }) {
      "Organization $organizationId not found"
    }
    ServiceAccountContext.runWithServiceAccount<Unit>(ServiceAccount.RECORD_INITIALIZER) {
      SessionContextProvider.initOrganization(organization)
      try {
        val location = checkNotNull(locationCache.getAllLocations().find { location -> location.id == locationId }) {
          "Location $locationId not found"
        }
        SessionContextProvider.initLocation(location)
        block()
      } finally {
        SessionContextProvider.clear()
      }
    }
  }
}
