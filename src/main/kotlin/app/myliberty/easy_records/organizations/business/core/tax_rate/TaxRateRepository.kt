package app.myliberty.easy_records.organizations.business.core.tax_rate

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.util.UUID

@Repository
interface TaxRateRepository : JpaRepository<TaxRateEntity, UUID> {

    fun findAllByOrgJurisdictionTaxTypeId(orgJurisdictionTaxTypeId: UUID): List<TaxRateEntity>

    fun findAllByOrgTaxTypeCategoryIdIn(orgTaxTypeCategoryIds: Collection<UUID>): List<TaxRateEntity>

    @Query("SELECT r.orgJurisdictionTaxTypeId FROM TaxRateEntity r WHERE r.id = :taxRateId")
    fun findOrgJurisdictionTaxTypeIdByTaxRateId(taxRateId: UUID): UUID?

    @Query("""
        SELECT r FROM TaxRateEntity r
        WHERE r.orgTaxTypeCategoryId IS NULL
        AND r.startDate <= :date
        AND (r.endDate IS NULL OR r.endDate >= :date)
    """)
    fun findActiveWholeTransactionRatesByDate(date: LocalDate): List<TaxRateEntity>

    @Query("""
        SELECT r FROM TaxRateEntity r
        WHERE r.orgTaxTypeCategoryId IS NOT NULL
        AND r.startDate <= :date
        AND (r.endDate IS NULL OR r.endDate >= :date)
    """)
    fun findActiveCategoryRatesByDate(date: LocalDate): List<TaxRateEntity>

    @Query("""
        SELECT CASE WHEN COUNT(r) > 0 THEN true ELSE false END FROM TaxRateEntity r
        WHERE r.orgTaxTypeCategoryId = :orgTaxTypeCategoryId
        AND r.id <> :excludedRateId
        AND r.startDate <= :date
        AND (r.endDate IS NULL OR r.endDate >= :date)
    """)
    fun existsRateInForceOn(orgTaxTypeCategoryId: UUID, date: LocalDate, excludedRateId: UUID): Boolean

    @Query("""
        SELECT DISTINCT r.orgTaxTypeCategoryId FROM TaxRateEntity r
        WHERE r.orgTaxTypeCategoryId IS NOT NULL
        AND (r.endDate IS NULL OR r.endDate >= :date)
    """)
    fun findOrgTaxTypeCategoryIdsWithCurrentOrFutureRate(date: LocalDate): List<UUID>

    @Query("""
        SELECT r.orgTaxTypeCategoryId AS orgTaxTypeCategoryId, COUNT(r) AS rateCount FROM TaxRateEntity r
        WHERE r.orgTaxTypeCategoryId IN :orgTaxTypeCategoryIds
        AND (r.endDate IS NULL OR r.endDate >= :date)
        GROUP BY r.orgTaxTypeCategoryId
    """)
    fun countCurrentOrFutureRatesByCategory(
        orgTaxTypeCategoryIds: Collection<UUID>,
        date: LocalDate
    ): List<TaxRateCategoryCount>
}

interface TaxRateCategoryCount {
    val orgTaxTypeCategoryId: UUID
    val rateCount: Long
}
