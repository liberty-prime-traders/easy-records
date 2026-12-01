package app.myliberty.easy_records.locations.business.retail.sale

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface SaleLineRepository : JpaRepository<SaleLineEntity, UUID> {

    fun findBySaleId(saleId: UUID): List<SaleLineEntity>

    fun findBySaleIdInOrderByCreatedOnAscIdAsc(saleIds: Collection<UUID>): List<SaleLineEntity>

    fun findByReferenceNumberIn(referenceNumbers: Collection<String>): List<SaleLineEntity>
}
