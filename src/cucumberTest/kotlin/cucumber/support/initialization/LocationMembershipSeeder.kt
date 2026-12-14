package app.myliberty.easy_records.cucumber.support.initialization

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.core.location_user.LocationUserCache
import app.myliberty.easy_records.locations.business.core.location_user.api.LocationUserInsertDto
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class LocationMembershipSeeder(private val locationUserCache: LocationUserCache) {

  // Needs the location session. Membership only, no roles: scenarios that test access grant their own.
  // The location schema is reset per scenario, so the membership is re-created on every reset.
  @TransactionalOnLocationSchema
  fun ensureMember(userId: UUID) {
    val existingMembership = locationUserCache.getLocationUsers().find { it.userId == userId }
    when {
      existingMembership == null -> locationUserCache.create(LocationUserInsertDto(userId = userId))
      !existingMembership.isActive() -> locationUserCache.save(existingMembership.copy(endOn = null))
    }
  }
}
