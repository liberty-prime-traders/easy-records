package app.myliberty.easy_records.locations.business.retail.stock_count

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table
import app.myliberty.easy_records.util.model.HasCreatorEntity
import app.myliberty.easy_records.util.model.TableNames
import org.hibernate.envers.Audited
import java.math.BigDecimal
import java.util.UUID

@Audited
@Entity
@Table(name = TableNames.STOCK_COUNT_LINE_REASON)
class StockCountLineReasonEntity(
    @Column(name = "stock_count_line_id", nullable = false, updatable = false)
    var stockCountLineId: UUID,

    @Column(name = "stock_movement_reason_id", nullable = false, updatable = false)
    var stockMovementReasonId: UUID,

    @Column(name = "user_provided_quantity", nullable = false, precision = 19, scale = 4, updatable = false)
    var userProvidedQuantity: BigDecimal,

    @Column(name = "unit_id", nullable = false, updatable = false)
    var unitId: UUID,

    @Column(name = "storage_units_per_user_provided_unit", nullable = false, updatable = false)
    var storageUnitsPerUserProvidedUnit: Long,

    @Column(name = "storage_quantity", nullable = false, precision = 28, scale = 4, updatable = false)
    var storageQuantity: BigDecimal
) : HasCreatorEntity()
