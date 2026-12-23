package app.myliberty.easy_records.locations.business.retail.stock_count

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table
import app.myliberty.easy_records.util.model.HasCreatorEntity
import app.myliberty.easy_records.util.model.TableNames
import java.util.UUID

@Entity
@Table(name = TableNames.STOCK_COUNT_ADJUSTMENT)
class StockCountAdjustmentEntity(

    @Column(name = "stock_count_line_id", nullable = false, updatable = false)
    var stockCountLineId: UUID,

    @Column(name = "stock_count_line_reason_id", updatable = false)
    var stockCountLineReasonId: UUID? = null,

    @Column(name = "stock_adjustment_id", nullable = false, updatable = false)
    var stockAdjustmentId: UUID
) : HasCreatorEntity()
