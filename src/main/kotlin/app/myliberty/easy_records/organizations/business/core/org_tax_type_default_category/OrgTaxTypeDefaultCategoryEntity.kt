package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table
import app.myliberty.easy_records.util.annotations.HasReference
import app.myliberty.easy_records.util.model.ExpirableDateAssignmentEntity
import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.model.TableNames
import org.hibernate.envers.Audited
import java.time.LocalDate
import java.util.UUID

@Audited
@Entity
@Table(name = TableNames.ORG_TAX_TYPE_DEFAULT_CATEGORY)
@HasReference(tableName = TableName.ORG_TAX_TYPE_DEFAULT_CATEGORY)
class OrgTaxTypeDefaultCategoryEntity(

    @Column(name = "org_jurisdiction_tax_type_id", nullable = false, updatable = false)
    var orgJurisdictionTaxTypeId: UUID,

    @Column(name = "org_tax_type_category_id", nullable = false, updatable = false)
    var orgTaxTypeCategoryId: UUID,

    startDate: LocalDate,
    endDate: LocalDate? = null

) : ExpirableDateAssignmentEntity(startDate, endDate)
