package app.myliberty.easy_records.locations.business.retail.stock_count

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface StockCountAdjustmentRepository : JpaRepository<StockCountAdjustmentEntity, UUID> {

    fun countByStockCountLineIdIn(stockCountLineIds: Collection<UUID>): Long

    fun existsByStockCountLineIdAndStockCountLineReasonIdIsNull(stockCountLineId: UUID): Boolean

    fun existsByStockCountLineReasonId(stockCountLineReasonId: UUID): Boolean
}
