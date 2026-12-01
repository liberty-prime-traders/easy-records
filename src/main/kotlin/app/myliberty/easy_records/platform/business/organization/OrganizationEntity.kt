package app.myliberty.easy_records.platform.business.organization

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table
import app.myliberty.easy_records.platform.business.organization.api.OrganizationBusinessType
import jakarta.persistence.Convert
import app.myliberty.easy_records.util.annotations.HasReference
import app.myliberty.easy_records.util.model.HasReferenceEntity
import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.model.TableNames
import org.hibernate.envers.Audited
import org.hibernate.envers.NotAudited
import java.util.UUID

@Audited
@Entity
@Table(name = TableNames.ORGANIZATION)
@HasReference(tableName = TableName.ORGANIZATION)
class OrganizationEntity(

    @Column(name = "name")
    var name: String,

    @Convert(converter = OrganizationBusinessTypeConverter::class)
    @Column(name = "business_type", length = 5, nullable = false)
    var businessType: OrganizationBusinessType = OrganizationBusinessType.RETAIL,

    @Column(name = "description")
    var description: String? = null,

    @Column(name = "private", nullable = false)
    var hidden: Boolean = false,

    @Column(name = "current_db_version_id")
    var currentDbVersionId: UUID? = null,

    @NotAudited
    @Column(name = "creation_pass_id", updatable = false)
    var creationPassId: UUID? = null,

    @NotAudited
    @Column(name = "subdomain", updatable = false)
    var subdomain: String? = null,

    @NotAudited
    @Column(name = "schema_name", length = 100, nullable = false, updatable = false)
    var schemaName: String? = null,

    @Column(name = "timezone", length = 50)
    var timezone: String? = null

): HasReferenceEntity()
