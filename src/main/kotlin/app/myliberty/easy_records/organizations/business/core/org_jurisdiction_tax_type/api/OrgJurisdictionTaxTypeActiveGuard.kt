package app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api

import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.util.MessageBlock
import app.myliberty.easy_records.util.MessagePart
import app.myliberty.easy_records.util.MessageParts
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class OrgJurisdictionTaxTypeActiveGuard(
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher
) {

    fun requireActive(orgJurisdictionTaxTypeId: UUID) {
        val orgJurisdictionTaxType = orgJurisdictionTaxTypeFetcher.getDto(orgJurisdictionTaxTypeId)
        if (orgJurisdictionTaxType.status == OrgJurisdictionTaxTypeStatus.ACTIVE) return
        val taxLabel = jurisdictionTaxTypeFetcher.buildIndex()
            .getValue(orgJurisdictionTaxType.jurisdictionTaxTypeId)
            .label
        throw LibertyGenericException(
            MessageParts.ofBlocks(
                MessageBlock.text(
                    "This tax is not active.",
                    MessagePart.bold(taxLabel),
                    MessagePart.plain(" is not active, so its rates and default tax categories can't be changed.")
                ),
                MessageBlock.text(MessagePart.plain("Activate it first, then try again."))
            )
        )
    }
}
