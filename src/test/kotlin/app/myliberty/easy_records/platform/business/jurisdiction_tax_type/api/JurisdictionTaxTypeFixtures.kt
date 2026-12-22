package app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api

import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCalculationMethod
import app.myliberty.easy_records.platform.business.tax_type.api.TaxRecoveryType
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeCode
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeDto
import java.time.OffsetDateTime
import java.util.UUID

fun taxTypeDto(
    id: UUID = UUID.randomUUID(),
    name: String = "Levy",
    code: TaxTypeCode = TaxTypeCode.LEVY,
    taxApplicationLevel: TaxApplicationLevel = TaxApplicationLevel.LINE_ITEM,
    taxRecoveryType: TaxRecoveryType = TaxRecoveryType.NON_RECOVERABLE
) = TaxTypeDto(
    id = id,
    createdById = UUID.randomUUID(),
    createdOn = OffsetDateTime.now(),
    referenceNumber = "TT000001",
    name = name,
    calculationMethod = TaxCalculationMethod.entries.first(),
    taxRecoveryType = taxRecoveryType,
    taxApplicationLevel = taxApplicationLevel,
    taxTriggers = emptySet(),
    code = code
)

fun jurisdictionDto(
    id: UUID = UUID.randomUUID(),
    name: String = "Kenya",
    parentJurisdictionId: UUID? = null
) = JurisdictionDto(
    id = id,
    createdById = UUID.randomUUID(),
    createdOn = OffsetDateTime.now(),
    referenceNumber = "JU000001",
    name = name,
    jurisdictionTypeId = UUID.randomUUID(),
    parentJurisdictionId = parentJurisdictionId,
    code = "KE"
)

fun jurisdictionTaxTypeDto(
    id: UUID = UUID.randomUUID(),
    taxTypeId: UUID,
    jurisdictionId: UUID
) = JurisdictionTaxTypeDto(
    id = id,
    createdById = UUID.randomUUID(),
    createdOn = OffsetDateTime.now(),
    taxTypeId = taxTypeId,
    jurisdictionId = jurisdictionId,
    code = JurisdictionTaxCode.KE_VAT
)
