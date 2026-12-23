package app.myliberty.easy_records.locations.business.retail.stock_adjustment

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface StockAdjustmentRepository : JpaRepository<StockAdjustmentEntity, UUID> {

    fun findByReferenceNumber(referenceNumber: String): StockAdjustmentEntity?

    fun findByReferenceNumberIn(referenceNumbers: Collection<String>): List<StockAdjustmentEntity>
}
