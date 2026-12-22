package app.myliberty.easy_records.locations.business.retail.stock

import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Table
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.FifoLayer
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.StockEntryFifoDto
import app.myliberty.easy_records.locations.business.retail.stock.api.StockEntryStatus
import app.myliberty.easy_records.locations.business.retail.stock.api.StockEntryStatusConverter
import app.myliberty.easy_records.organizations.business.retail.stock_item_source.api.StockItemSourceConverter
import app.myliberty.easy_records.organizations.business.retail.stock_item_source.api.StockItemSource
import app.myliberty.easy_records.util.annotations.HasReference
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.model.HasReferenceEntity
import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.model.TableNames
import org.hibernate.envers.Audited
import org.hibernate.envers.NotAudited
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

@Audited
@Entity
@Table(name = TableNames.STOCK_ENTRY)
@HasReference(tableName = TableName.STOCK_ENTRY)
class StockEntryEntity(

  @Column(name = "location_product_id", nullable = false)
  var locationProductId: UUID,

  @Column(name = "source_type", length = 5)
  @Convert(converter = StockItemSourceConverter::class)
  var sourceType: StockItemSource? = null,

  @Column(name = "document_reference", length = 30)
  var documentReference: String? = null,

  @Column(name = "detail_reference", length = 30)
  var detailReference: String? = null,

  @Column(name = "storage_batch_size", nullable = false, precision = 28, scale = 4, updatable = false)
  var storageBatchSize: BigDecimal,

  @Column(name = "storage_quantity_remaining", nullable = false, precision = 28, scale = 4)
  var storageQuantityRemaining: BigDecimal,

  @Column(name = "priority")
  var priority: Int,

  // Derived from batchCost / storageBatchSize, for display and grouping layers of equal rate: costing prorates batchCost, never multiplies this.
  @Column(name = "unit_cost", nullable = false, precision = 28, scale = 10)
  var unitCost: BigDecimal,

  @Column(name = "batch_cost", nullable = false, precision = 28, scale = 4, updatable = false)
  var batchCost: BigDecimal,

  @Column(name = "cost_remaining", nullable = false, precision = 28, scale = 4)
  var costRemaining: BigDecimal,

  @Column(name = "status", nullable = false, length = 5)
  @Convert(converter = StockEntryStatusConverter::class)
  var status: StockEntryStatus = StockEntryStatus.ACTIVE,

  // Place in the FIFO order, not an insert time: a replacement layer carries the revised layer's value. Stamped with
  // the current time at persist when absent.
  @NotAudited
  @Column(name = "activated_on", updatable = false)
  var activatedOn: OffsetDateTime? = null

) : HasReferenceEntity() {

  override fun prePersist() {
    super.prePersist()
    if (activatedOn == null) activatedOn = DateTimes.Offset.Now.system()
  }

  fun requiredActivatedOn(): OffsetDateTime = activatedOn
    ?: throw LibertyGenericException("Stock entry ${id} is missing its activatedOn timestamp")

  fun toFifoLayer() = FifoLayer(requiredId(), storageQuantityRemaining, costRemaining, storageBatchSize, batchCost)

  fun toFifoDto() = StockEntryFifoDto(requiredReference(), locationProductId, unitCost, toFifoLayer())
}
