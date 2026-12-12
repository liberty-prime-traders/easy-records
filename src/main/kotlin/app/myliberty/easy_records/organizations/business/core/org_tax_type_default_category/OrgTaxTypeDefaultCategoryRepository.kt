package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.util.UUID

@Repository
interface OrgTaxTypeDefaultCategoryRepository : JpaRepository<OrgTaxTypeDefaultCategoryEntity, UUID> {

    fun findAllByOrgJurisdictionTaxTypeIdOrderByStartDateAsc(
        orgJurisdictionTaxTypeId: UUID
    ): List<OrgTaxTypeDefaultCategoryEntity>

    fun findAllByOrgJurisdictionTaxTypeIdIn(
        orgJurisdictionTaxTypeIds: Collection<UUID>
    ): List<OrgTaxTypeDefaultCategoryEntity>

    fun findAllByOrgTaxTypeCategoryIdIn(orgTaxTypeCategoryIds: Collection<UUID>): List<OrgTaxTypeDefaultCategoryEntity>

    @Query("""
        SELECT d FROM OrgTaxTypeDefaultCategoryEntity d
        WHERE d.orgJurisdictionTaxTypeId = :orgJurisdictionTaxTypeId
        AND d.startDate <= :date
        AND (d.endDate IS NULL OR d.endDate >= :date)
    """)
    fun findCoveringDate(orgJurisdictionTaxTypeId: UUID, date: LocalDate): OrgTaxTypeDefaultCategoryEntity?
}
