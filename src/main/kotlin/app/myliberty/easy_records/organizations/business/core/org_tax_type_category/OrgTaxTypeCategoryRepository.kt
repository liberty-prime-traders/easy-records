package app.myliberty.easy_records.organizations.business.core.org_tax_type_category

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface OrgTaxTypeCategoryRepository : JpaRepository<OrgTaxTypeCategoryEntity, UUID> {

    @Query("""
        SELECT c FROM OrgTaxTypeCategoryEntity c
        WHERE c.orgJurisdictionTaxTypeId IN :orgJurisdictionTaxTypeIds
        AND c.endDate IS NULL
    """)
    fun findOpenCategories(orgJurisdictionTaxTypeIds: Collection<UUID>): List<OrgTaxTypeCategoryEntity>

    @Query("""
        SELECT c.id FROM OrgTaxTypeCategoryEntity c
        WHERE c.orgJurisdictionTaxTypeId = :orgJurisdictionTaxTypeId
        AND c.taxCategory = :taxCategory
        AND c.endDate IS NULL
    """)
    fun findOpenCategoryId(orgJurisdictionTaxTypeId: UUID, taxCategory: TaxCategory): UUID?
}
