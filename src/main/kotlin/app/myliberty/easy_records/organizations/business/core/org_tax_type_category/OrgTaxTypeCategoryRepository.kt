package app.myliberty.easy_records.organizations.business.core.org_tax_type_category

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface OrgTaxTypeCategoryRepository : JpaRepository<OrgTaxTypeCategoryEntity, UUID> {

    fun findAllByOrgJurisdictionTaxTypeIdIn(orgJurisdictionTaxTypeIds: Collection<UUID>): List<OrgTaxTypeCategoryEntity>

    fun findByOrgJurisdictionTaxTypeIdAndTaxCategoryAndEndDateIsNull(
        orgJurisdictionTaxTypeId: UUID,
        taxCategory: TaxCategory
    ): OrgTaxTypeCategoryEntity?
}
