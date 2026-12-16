package app.myliberty.easy_records.locations.business.retail.stock_count

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface StockCountLineReasonRepository : JpaRepository<StockCountLineReasonEntity, UUID> {
    fun findByStockCountLineId(stockCountLineId: UUID): List<StockCountLineReasonEntity>

    fun findByStockCountLineIdIn(stockCountLineIds: Collection<UUID>): List<StockCountLineReasonEntity>
}
