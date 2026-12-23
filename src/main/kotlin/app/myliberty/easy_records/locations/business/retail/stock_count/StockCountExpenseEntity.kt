package app.myliberty.easy_records.locations.business.retail.stock_count

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table
import app.myliberty.easy_records.util.model.HasCreatorEntity
import app.myliberty.easy_records.util.model.TableNames
import java.util.UUID

@Entity
@Table(name = TableNames.STOCK_COUNT_EXPENSE)
class StockCountExpenseEntity(
    @Column(name = "stock_count_id", nullable = false, updatable = false)
    var stockCountId: UUID,

    @Column(name = "expense_id", nullable = false, updatable = false)
    var expenseId: UUID
) : HasCreatorEntity()
