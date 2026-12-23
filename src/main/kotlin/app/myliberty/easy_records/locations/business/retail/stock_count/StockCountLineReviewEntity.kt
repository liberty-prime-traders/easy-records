package app.myliberty.easy_records.locations.business.retail.stock_count

import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Table
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountUncountedDecision
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountUncountedDecisionConverter
import app.myliberty.easy_records.util.model.HasCreatorEntity
import app.myliberty.easy_records.util.model.TableNames
import org.hibernate.envers.Audited
import java.time.OffsetDateTime
import java.util.UUID

@Audited
@Entity
@Table(name = TableNames.STOCK_COUNT_LINE_REVIEW)
class StockCountLineReviewEntity(
    @Column(name = "stock_count_line_id", nullable = false, updatable = false)
    var stockCountLineId: UUID,

    @Column(name = "decision", nullable = false, length = 5, updatable = false)
    @Convert(converter = StockCountUncountedDecisionConverter::class)
    var decision: StockCountUncountedDecision,

    @Column(name = "overridden_on")
    var overriddenOn: OffsetDateTime? = null
) : HasCreatorEntity()
