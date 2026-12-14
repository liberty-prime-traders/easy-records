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
@Table(name = TableNames.STOCK_COUNT_LINE)
class StockCountLineEntity(
    @Column(name = "stock_count_id", nullable = false, updatable = false)
    var stockCountId: UUID,

    @Column(name = "location_product_id", nullable = false, updatable = false)
    var locationProductId: UUID,

    @Column(name = "expected_storage_quantity", nullable = false, precision = 28, scale = 4, updatable = false)
    var expectedStorageQuantity: BigDecimal,

    @Column(name = "user_provided_quantity", precision = 19, scale = 4)
    var userProvidedQuantity: BigDecimal? = null,

    @Column(name = "unit_id")
    var unitId: UUID? = null,

    @Column(name = "storage_units_per_user_provided_unit")
    var storageUnitsPerUserProvidedUnit: Long? = null,

    @Column(name = "storage_counted_quantity", precision = 28, scale = 4)
    var storageCountedQuantity: BigDecimal? = null
) : HasCreatorEntity()
