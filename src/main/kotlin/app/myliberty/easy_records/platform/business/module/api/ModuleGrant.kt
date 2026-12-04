package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import java.time.OffsetDateTime
import java.util.UUID

data class ModuleGrant(
    val module: Module,
    val locationId: UUID?,
    val createdOn: OffsetDateTime,
    val createdById: UUID,
    val revokedAt: OffsetDateTime?,
    val revokedBy: UUID?,
) {
    val isActive: Boolean get() = revokedAt == null
}
