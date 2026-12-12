package app.myliberty.easy_records.organizations.business.core.tax_treatment.api

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.OrgDefaultPriceBasisFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import app.myliberty.easy_records.platform.business.tax_type_trigger.api.TaxTypeTriggerFetcher
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.UUID

@Service
class TaxTreatmentResolver(
    private val taxTypeTriggerFetcher: TaxTypeTriggerFetcher,
    private val orgDefaultPriceBasisFetcher: OrgDefaultPriceBasisFetcher
) {

    /** Null means the tax type has no trigger row covering the date, so the tax does not apply to the event. */
    fun resolve(taxTypeId: UUID, trigger: TaxTrigger, eventDate: LocalDate): ResolvedTaxTreatment? {
        val triggerRow = taxTypeTriggerFetcher.findCovering(taxTypeId, trigger, eventDate) ?: return null
        val paidBy = triggerRow.paidBy
        if (trigger.chargesSomeone() && paidBy == null)
            throw LibertyGenericException("The ${trigger.name.lowercase()} trigger does not say who pays")
        if (paidBy == PaidBy.BUSINESS)
            return ResolvedTaxTreatment(TaxTreatment.BUSINESS_PAID, paidBy = PaidBy.BUSINESS, priceBasis = null)
        val priceBasis = orgDefaultPriceBasisFetcher.resolve(trigger.owningModule, trigger.direction, eventDate)
        return ResolvedTaxTreatment(
            treatment = TaxTreatment.of(paidBy, priceBasis),
            paidBy = paidBy,
            priceBasis = priceBasis
        )
    }
}
