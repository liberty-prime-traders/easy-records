package app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import java.util.UUID

data class OrgJurisdictionTaxTypeInsertDto(
    val jurisdictionTaxTypeId: UUID,
    val status: OrgJurisdictionTaxTypeStatus = OrgJurisdictionTaxTypeStatus.ACTIVE,
    val payableAccountCode: String,
    val recoverableAccountCode: String? = null,
    val defaultTaxCategory: TaxCategory? = null
)
