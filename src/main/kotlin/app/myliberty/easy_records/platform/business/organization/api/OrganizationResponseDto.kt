package app.myliberty.easy_records.platform.business.organization.api

import com.fasterxml.jackson.databind.annotation.JsonSerialize
import app.myliberty.easy_records.configuration.serializer.DatesToMillis
import app.myliberty.easy_records.cross_tier.core.module.Module
import java.io.Serializable
import java.time.OffsetDateTime
import java.util.UUID

data class OrganizationResponseDto(
    val id: UUID,
    val createdBy: String,
    @field:JsonSerialize(using = DatesToMillis::class)
    val createdOn: OffsetDateTime?,
    val name: String?,
    val description: String?,
    val hidden: Boolean,
    val currentDbVersion: String?,
    val creationPassReferenceNumber: String?,
    val subdomain: String?,
    val referenceNumber: String?,
    val businessType: OrganizationBusinessType
) : Serializable {
    val modules: Set<Module>
        get() = setOf(businessType.module)
}
