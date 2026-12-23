package app.myliberty.easy_records.locations.business.retail.stock_count

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.AttributeOverride
import jakarta.persistence.Table
import app.myliberty.easy_records.util.model.HasCreatorEntity
import app.myliberty.easy_records.util.model.TableNames
import org.hibernate.envers.Audited
import java.math.BigDecimal
import java.util.UUID

@Audited
@Entity
@Table(name = TableNames.STOCK_COUNT_LINE_SURPLUS_COST)
@AttributeOverride(
    name = "id",
    column = Column(name = "stock_count_line_reason_id", nullable = false)
)
class StockCountLineSurplusCostEntity(

    @Column(name = "unit_cost", nullable = false, precision = 28, scale = 10)
    var unitCost: BigDecimal,

    @Column(name = "unit_id", nullable = false)
    var unitId: UUID,

    @Column(name = "storage_units_per_user_provided_unit", nullable = false)
    var storageUnitsPerUserProvidedUnit: Long
) : HasCreatorEntity()
