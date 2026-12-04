package app.myliberty.easy_records.platform.business.module

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.util.model.HasCreatorEntity
import app.myliberty.easy_records.util.model.TableNames
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = TableNames.MODULE_GRANT)
class ModuleGrantEntity(

    @Column(name = "organization_id", nullable = false, updatable = false)
    var organizationId: UUID,

    @Column(name = "location_id", updatable = false)
    var locationId: UUID?,

    @Column(name = "module", length = 5, nullable = false, updatable = false)
    var module: Module,

    @Column(name = "revoked_at")
    var revokedAt: OffsetDateTime? = null,

    @Column(name = "revoked_by")
    var revokedBy: UUID? = null,
) : HasCreatorEntity()
