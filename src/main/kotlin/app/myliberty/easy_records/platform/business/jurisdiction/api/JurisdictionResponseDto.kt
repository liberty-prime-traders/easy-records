package app.myliberty.easy_records.platform.business.jurisdiction.api

import java.io.Serializable
import java.time.OffsetDateTime
import java.util.UUID

data class JurisdictionResponseDto(
    val id: UUID,
    val referenceNumber: String,
    val createdOn: OffsetDateTime?,
    val name: String,
    val jurisdictionTypeId: UUID,
    val jurisdictionType: String?,
    val parentJurisdictionId: UUID?,
    val parentJurisdiction: String?,
    val taxTypes: List<UUID>,
    val code: String?
) : Serializable
