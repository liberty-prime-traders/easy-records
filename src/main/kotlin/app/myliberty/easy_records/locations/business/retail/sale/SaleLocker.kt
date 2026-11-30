package app.myliberty.easy_records.locations.business.retail.sale

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.core.lock.api.EntityAdvisoryLock
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.util.business.lock.LockNamespaces
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import java.util.UUID

@Component
class SaleLocker(
    private val saleRepository: SaleRepository,
    private val entityAdvisoryLock: EntityAdvisoryLock,
) {

    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun lockAndGetSale(saleId: UUID): SaleEntity = lockAndGetSales(listOf(saleId)).single()

    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun lockAndGetSales(saleIds: List<UUID>): List<SaleEntity> {
        saleIds.sorted().forEach { entityAdvisoryLock.acquire(LockNamespaces.SALE, it) }
        val saleEntities = saleRepository.findAllById(saleIds)
        val missingSaleId = saleIds.firstOrNull { saleId -> saleEntities.none { it.id == saleId } }
        if (missingSaleId != null) throw SaleFailure(
            SaleFailureCode.Sale.SALE_NO_LONGER_EXISTS,
            "Sale $missingSaleId no longer exists"
        )
        return saleEntities
    }

    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun loadDraftAtVersion(saleId: UUID, expectedVersion: Long?): SaleEntity {
        val sale = lockAndGetSale(saleId)
        if (sale.status != SaleStatus.DRAFT) {
            throw SaleFailure(SaleFailureCode.Sale.NOT_A_DRAFT, "Sale ${sale.requiredReference()} is not a draft")
        }
        val expected = expectedVersion
            ?: throw SaleFailure(
                SaleFailureCode.Sale.EXPECTED_VERSION_MISSING,
                "Expected version must be supplied when committing an existing sale"
            )
        if (sale.version != expected) {
            throw SaleFailure(SaleFailureCode.Sale.MODIFIED_SINCE_OPENED, 
                "Sale ${sale.requiredReference()} has been modified since you opened it — please reload and try again"
            )
        }
        return sale
    }
}
