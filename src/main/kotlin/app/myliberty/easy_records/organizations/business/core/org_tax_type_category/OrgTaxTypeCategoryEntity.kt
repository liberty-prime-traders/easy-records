package app.myliberty.easy_records.organizations.business.core.org_tax_type_category

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategoryConverter
import app.myliberty.easy_records.util.annotations.HasReference
import app.myliberty.easy_records.util.model.ExpirableDateAssignmentEntity
import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.model.TableNames
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Table
import org.hibernate.envers.Audited
import java.time.LocalDate
import java.util.UUID

@Audited
@Entity
@Table(name = TableNames.ORG_TAX_TYPE_CATEGORY)
@HasReference(tableName = TableName.ORG_TAX_TYPE_CATEGORY)
class OrgTaxTypeCategoryEntity(

    @Column(name = "org_jurisdiction_tax_type_id", nullable = false, updatable = false)
    var orgJurisdictionTaxTypeId: UUID,

    @Convert(converter = TaxCategoryConverter::class)
    @Column(name = "tax_category", length = 5, nullable = false, updatable = false)
    var taxCategory: TaxCategory,

    startDate: LocalDate,
    endDate: LocalDate? = null

) : ExpirableDateAssignmentEntity(startDate, endDate)
