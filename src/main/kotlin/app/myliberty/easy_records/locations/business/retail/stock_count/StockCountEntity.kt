package app.myliberty.easy_records.locations.business.retail.stock_count

import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Table
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountStatus
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountStatusConverter
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountType
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountTypeConverter
import app.myliberty.easy_records.util.annotations.HasReference
import app.myliberty.easy_records.util.model.HasReferenceEntity
import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.model.TableNames
import org.hibernate.envers.Audited
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@Audited
@Entity
@Table(name = TableNames.STOCK_COUNT)
@HasReference(tableName = TableName.STOCK_COUNT)
class StockCountEntity(

    @Column(name = "status", nullable = false, length = 5)
    @Convert(converter = StockCountStatusConverter::class)
    var status: StockCountStatus = StockCountStatus.DRAFT,

    @Column(name = "count_date", nullable = false)
    var countDate: LocalDate,

    @Column(name = "blind", nullable = false)
    var blind: Boolean = true,

    @Column(name = "count_type", length = 5)
    @Convert(converter = StockCountTypeConverter::class)
    var countType: StockCountType? = null,

    @Column(name = "started_on")
    var startedOn: OffsetDateTime? = null,

    @Column(name = "started_by_id")
    var startedById: UUID? = null,

    @Column(name = "reviewed_on")
    var reviewedOn: OffsetDateTime? = null,

    @Column(name = "closed_on")
    var closedOn: OffsetDateTime? = null
) : HasReferenceEntity()
