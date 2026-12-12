package app.myliberty.easy_records.organizations.business.core.org_default_price_basis

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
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

@Audited
@Entity
@Table(name = TableNames.ORG_DEFAULT_PRICE_BASIS)
@HasReference(tableName = TableName.ORG_DEFAULT_PRICE_BASIS)
class OrgDefaultPriceBasisEntity(

    @Convert(converter = OrgDefaultPriceBasisModuleConverter::class)
    @Column(name = "module", length = 5, nullable = false, updatable = false)
    var module: Module,

    @Convert(converter = OrgDefaultPriceBasisDirectionConverter::class)
    @Column(name = "direction", length = 1, nullable = false, updatable = false)
    var direction: TaxDirection,

    @Convert(converter = PriceBasisConverter::class)
    @Column(name = "price_basis", length = 5, nullable = false, updatable = false)
    var priceBasis: PriceBasis,

    startDate: LocalDate,
    endDate: LocalDate? = null

) : ExpirableDateAssignmentEntity(startDate, endDate)
