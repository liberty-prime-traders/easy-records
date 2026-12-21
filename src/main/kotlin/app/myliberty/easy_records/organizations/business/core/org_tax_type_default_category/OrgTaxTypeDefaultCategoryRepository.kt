package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.util.UUID

@Repository
interface OrgTaxTypeDefaultCategoryRepository : JpaRepository<OrgTaxTypeDefaultCategoryEntity, UUID> {

    fun findAllByOrgJurisdictionTaxTypeId(
        orgJurisdictionTaxTypeId: UUID
    ): List<OrgTaxTypeDefaultCategoryEntity>

    @Query("""
        SELECT d FROM OrgTaxTypeDefaultCategoryEntity d
        WHERE d.orgJurisdictionTaxTypeId = :orgJurisdictionTaxTypeId
        AND d.endDate IS NULL
    """)
    fun findOpenDefault(orgJurisdictionTaxTypeId: UUID): OrgTaxTypeDefaultCategoryEntity?

    @Query("SELECT d.orgJurisdictionTaxTypeId FROM OrgTaxTypeDefaultCategoryEntity d WHERE d.id = :id")
    fun findOrgJurisdictionTaxTypeIdById(id: UUID): UUID?

    @Query("""
        SELECT d.orgTaxTypeCategoryId AS orgTaxTypeCategoryId, COUNT(d) AS referenceCount
        FROM OrgTaxTypeDefaultCategoryEntity d
        WHERE d.orgTaxTypeCategoryId IN :orgTaxTypeCategoryIds
        AND (d.endDate IS NULL OR d.endDate >= :asOfDate)
        GROUP BY d.orgTaxTypeCategoryId
    """)
    fun countCurrentOrFutureByCategory(
        orgTaxTypeCategoryIds: Collection<UUID>,
        asOfDate: LocalDate
    ): List<OrgTaxTypeDefaultCategoryReferenceCount>

    @Query("""
        SELECT d FROM OrgTaxTypeDefaultCategoryEntity d
        WHERE d.orgJurisdictionTaxTypeId IN :orgJurisdictionTaxTypeIds
        AND d.startDate <= :date
        AND (d.endDate IS NULL OR d.endDate >= :date)
    """)
    fun findAllCoveringDate(
        orgJurisdictionTaxTypeIds: Collection<UUID>,
        date: LocalDate
    ): List<OrgTaxTypeDefaultCategoryEntity>
}
