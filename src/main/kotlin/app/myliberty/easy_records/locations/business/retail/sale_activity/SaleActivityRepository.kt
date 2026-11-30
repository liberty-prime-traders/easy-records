package app.myliberty.easy_records.locations.business.retail.sale_activity

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface SaleActivityRepository : JpaRepository<SaleActivityEntity, UUID> {

    @Modifying
    @Query(
        "update SaleActivityEntity activity set activity.saleId = :saleId " +
            "where activity.sessionId = :sessionId and activity.saleId is null"
    )
    fun attachSaleToSessionRows(@Param("saleId") saleId: UUID, @Param("sessionId") sessionId: UUID): Int

    fun findBySessionId(sessionId: UUID): List<SaleActivityEntity>

    fun findBySaleId(saleId: UUID): List<SaleActivityEntity>

    @Query(value = "select nextval('seq_sale_activity_session_ref')", nativeQuery = true)
    fun nextSessionRef(): Long
}
