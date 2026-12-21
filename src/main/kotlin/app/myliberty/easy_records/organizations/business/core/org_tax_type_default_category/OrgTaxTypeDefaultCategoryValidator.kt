package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category

import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.DefaultCategoryStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryChangeDto
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class OrgTaxTypeDefaultCategoryValidator(
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val orgTaxTypeDefaultCategoryRepository: OrgTaxTypeDefaultCategoryRepository
) {

    fun validateDeletableAfterLock(defaultCategory: OrgTaxTypeDefaultCategoryEntity) {
        val status = DefaultCategoryStatus.of(
            defaultCategory.startDate,
            defaultCategory.endDate,
            DateTimes.Local.Now.organization()
        )
        if (status != DefaultCategoryStatus.FUTURE)
            throw LibertyGenericException("Only a default that has not started yet can be deleted")
    }

    fun validateChangeAfterLock(changeDto: OrgTaxTypeDefaultCategoryChangeDto, jurisdictionTaxTypeId: UUID) {
        val taxType = jurisdictionTaxTypeFetcher.getTaxType(jurisdictionTaxTypeId)
        if (taxType.taxApplicationLevel == TaxApplicationLevel.TRANSACTION)
            throw LibertyGenericException("This tax type applies to the whole transaction, so it has no default tax category")
        if (changeDto.taxCategory !in taxType.supportedTaxCategories())
            throw LibertyGenericException("${taxType.name} does not support the ${changeDto.taxCategory.label} tax category")
        val today = DateTimes.Local.Now.organization()
        if (!changeDto.startDate.isAfter(today))
            throw LibertyGenericException("The new default must start after today ($today)")

        val occupiedUntil = orgTaxTypeDefaultCategoryRepository
            .findAllByOrgJurisdictionTaxTypeId(changeDto.orgJurisdictionTaxTypeId)
            .maxOfOrNull { it.endDate ?: it.startDate }
        if (occupiedUntil != null && !changeDto.startDate.isAfter(occupiedUntil))
            throw LibertyGenericException("The new default must start after $occupiedUntil")
    }
}
