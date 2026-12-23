package app.myliberty.easy_records.locations.business.retail.stock_count

import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface StockCountRepository : JpaRepository<StockCountEntity, UUID> {
    fun findByReferenceNumber(referenceNumber: String): StockCountEntity?
    fun findByStatusIn(statuses: Collection<StockCountStatus>): List<StockCountEntity>
}
