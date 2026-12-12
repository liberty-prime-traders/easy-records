package app.myliberty.easy_records.organizations.business.core.tax_rate

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.util.UUID

@Repository
interface TaxRateRepository : JpaRepository<TaxRateEntity, UUID> {

    @Query("""
        SELECT r FROM TaxRateEntity r
        WHERE r.startDate <= :date
        AND (r.endDate IS NULL OR r.endDate >= :date)
    """)
    fun findActiveRateByDate(date: LocalDate): List<TaxRateEntity>

    @Query("""
        SELECT DISTINCT r.orgTaxTypeCategoryId FROM TaxRateEntity r
        WHERE r.orgTaxTypeCategoryId IS NOT NULL
        AND (r.endDate IS NULL OR r.endDate >= :date)
    """)
    fun findOrgTaxTypeCategoryIdsWithCurrentOrFutureRate(date: LocalDate): List<UUID>

    fun findAllByOrgTaxTypeCategoryIdIn(orgTaxTypeCategoryIds: Collection<UUID>): List<TaxRateEntity>
}
