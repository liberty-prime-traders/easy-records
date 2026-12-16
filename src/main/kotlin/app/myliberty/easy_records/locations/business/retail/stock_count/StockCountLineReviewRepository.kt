package app.myliberty.easy_records.locations.business.retail.stock_count

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface StockCountLineReviewRepository : JpaRepository<StockCountLineReviewEntity, UUID> {
    fun findByStockCountLineIdAndOverriddenOnIsNull(stockCountLineId: UUID): StockCountLineReviewEntity?

    fun findByStockCountLineIdIn(stockCountLineIds: Collection<UUID>): List<StockCountLineReviewEntity>
}
