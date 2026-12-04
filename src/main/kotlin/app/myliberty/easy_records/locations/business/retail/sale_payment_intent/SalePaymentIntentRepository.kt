package app.myliberty.easy_records.locations.business.retail.sale_payment_intent

import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentStatus
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface SalePaymentIntentRepository : JpaRepository<SalePaymentIntentEntity, UUID> {

    fun findBySessionRefAndSessionPaymentKey(sessionRef: Long, sessionPaymentKey: UUID): SalePaymentIntentEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findBySaleIdAndSessionPaymentKey(saleId: UUID, sessionPaymentKey: UUID): SalePaymentIntentEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findBySaleIdAndStatus(saleId: UUID, status: SalePaymentIntentStatus): List<SalePaymentIntentEntity>

    fun findByStatusOrderByCreatedOn(status: SalePaymentIntentStatus): List<SalePaymentIntentEntity>
}
