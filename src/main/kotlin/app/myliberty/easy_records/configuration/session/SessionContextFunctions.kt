package app.myliberty.easy_records.configuration.session

import app.myliberty.easy_records.organizations.business.core.location.api.LocationDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.platform.business.organization.api.OrganizationDto

fun <T> withSession(session: SessionContext, block: () -> T): T {
  SessionContextProvider.setSession(session)
  return try {
    block()
  } finally {
    SessionContextProvider.clear()
  }
}

fun <T> LocationService.withLocationSchema(schemaName: String, block: () -> T): T {
  val original = SessionContextProvider.getSession()
  if (original.location == null) {
    throw IllegalStateException("withLocationSchema called with no location in session — set a location context before switching schemas")
  }
  return withLocationSession(getBySchema(schemaName)) { block() }
}

fun <T> withLocationSession(location: LocationDto?, block: () -> T): T {
  val original = SessionContextProvider.getSession()
  val switched = original.copy(
    location = location?.let { LocationSession(id = it.id, schemaName = it.schemaName!!, timezone = it.timezone) }
  )
  SessionContextProvider.setSession(switched)
  return try {
    block()
  } finally {
    SessionContextProvider.setSession(original)
  }
}

// The session's location is dropped: location schemas are not reachable from another organization's context.
fun <T> withOrganizationSession(organization: OrganizationDto, block: () -> T): T {
  val original = SessionContextProvider.getSession()
  val switched = original.copy(
    organization = OrgSession(
      id = organization.id,
      schemaName = organization.schemaName!!,
      timezone = organization.timezone,
    ),
    location = null
  )
  SessionContextProvider.setSession(switched)
  return try {
    block()
  } finally {
    SessionContextProvider.setSession(original)
  }
}
