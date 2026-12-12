package app.myliberty.easy_records.organizations.business.core.tax_treatment.api

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.OrgDefaultPriceBasisFetcher
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import app.myliberty.easy_records.platform.business.tax_type_trigger.api.TaxTypeTriggerDto
import app.myliberty.easy_records.platform.business.tax_type_trigger.api.TaxTypeTriggerFetcher
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.util.UUID

class TaxTreatmentResolverTest {

    private val taxTypeId = UUID.randomUUID()
    private val eventDate = LocalDate.of(2026, 12, 11)
    private val taxTypeTriggerFetcher = mock(TaxTypeTriggerFetcher::class.java)
    private val orgDefaultPriceBasisFetcher = mock(OrgDefaultPriceBasisFetcher::class.java)
    private val taxTreatmentResolver = TaxTreatmentResolver(taxTypeTriggerFetcher, orgDefaultPriceBasisFetcher)

    @Test
    fun `a tax type with no trigger row on the date does not apply`() {
        `when`(taxTypeTriggerFetcher.findCovering(taxTypeId, TaxTrigger.SALE, eventDate)).thenReturn(null)

        assertNull(taxTreatmentResolver.resolve(taxTypeId, TaxTrigger.SALE, eventDate))
    }

    @Test
    fun `a sale tax the business pays itself is business paid and ignores the price basis`() {
        stubTriggerRow(TaxTrigger.SALE, paidBy = PaidBy.BUSINESS)

        val resolved = taxTreatmentResolver.resolve(taxTypeId, TaxTrigger.SALE, eventDate)

        assertEquals(ResolvedTaxTreatment(TaxTreatment.BUSINESS_PAID, PaidBy.BUSINESS, null), resolved)
    }

    @Test
    fun `a collected sale tax follows the sales price basis`() {
        stubTriggerRow(TaxTrigger.SALE, paidBy = PaidBy.PAYER)
        `when`(orgDefaultPriceBasisFetcher.resolve(TaxTrigger.SALE.owningModule, TaxTrigger.SALE.direction, eventDate))
            .thenReturn(PriceBasis.EXCLUDES_TAX)

        val resolved = taxTreatmentResolver.resolve(taxTypeId, TaxTrigger.SALE, eventDate)

        assertEquals(ResolvedTaxTreatment(TaxTreatment.ON_TOP, PaidBy.PAYER, PriceBasis.EXCLUDES_TAX), resolved)
    }

    @Test
    fun `a delivery tax follows the inventory price basis alone`() {
        stubTriggerRow(TaxTrigger.DELIVERY, paidBy = null)
        `when`(orgDefaultPriceBasisFetcher.resolve(TaxTrigger.DELIVERY.owningModule, TaxTrigger.DELIVERY.direction, eventDate))
            .thenReturn(PriceBasis.INCLUDES_TAX)

        val resolved = taxTreatmentResolver.resolve(taxTypeId, TaxTrigger.DELIVERY, eventDate)

        assertEquals(ResolvedTaxTreatment(TaxTreatment.INCLUDED, null, PriceBasis.INCLUDES_TAX), resolved)
    }

    @Test
    fun `a charging trigger row without an answer is refused`() {
        stubTriggerRow(TaxTrigger.SALE, paidBy = null)

        assertThrows(LibertyGenericException::class.java) {
            taxTreatmentResolver.resolve(taxTypeId, TaxTrigger.SALE, eventDate)
        }
    }

    @Test
    fun `a tax entry snapshot reads back to the same treatment`() {
        assertEquals(TaxTreatment.BUSINESS_PAID, TaxTreatment.of(false, null))
        assertEquals(TaxTreatment.INCLUDED, TaxTreatment.of(true, PriceBasis.INCLUDES_TAX))
        assertEquals(TaxTreatment.ON_TOP, TaxTreatment.of(true, PriceBasis.EXCLUDES_TAX))
        assertEquals(TaxTreatment.ON_TOP, TaxTreatment.of(null, PriceBasis.EXCLUDES_TAX))
    }

    private fun stubTriggerRow(trigger: TaxTrigger, paidBy: PaidBy?) {
        `when`(taxTypeTriggerFetcher.findCovering(taxTypeId, trigger, eventDate)).thenReturn(
            TaxTypeTriggerDto(UUID.randomUUID(), taxTypeId, trigger, paidBy, LocalDate.of(2026, 1, 1), null)
        )
    }
}
