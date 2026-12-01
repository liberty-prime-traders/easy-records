package app.myliberty.easy_records.organizations.business.core.location.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import java.io.Serializable
import java.time.OffsetDateTime
import java.util.UUID

data class LocationResponseDto(
    val id: UUID,
    val createdBy: String,
    val createdOn: OffsetDateTime?,
    val locationType: LocationType,
    val modules: Set<Module>,
    val name: String?,
    val description: String?,
    val referenceNumber: String?
) : Serializable
