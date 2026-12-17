package app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api

import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDefinition
import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDefinitions
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeCode

data class JurisdictionTaxDefinition(
    val code: JurisdictionTaxCode,
    val jurisdiction: JurisdictionDefinition,
    val taxTypeCode: TaxTypeCode
)

object JurisdictionTaxDefinitions {

    val all: List<JurisdictionTaxDefinition> = listOf(
        JurisdictionTaxDefinition(JurisdictionTaxCode.KE_VAT, JurisdictionDefinitions.KENYA, TaxTypeCode.VAT),
        JurisdictionTaxDefinition(JurisdictionTaxCode.KE_TOT, JurisdictionDefinitions.KENYA, TaxTypeCode.TOT)
    )
}
