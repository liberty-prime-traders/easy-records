package app.myliberty.easy_records.organizations.business.core.tax_rate

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.util.Optional
import java.util.UUID

class TaxRateLookupTest {

    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val standardCategoryId = UUID.randomUUID()
    private val reducedCategoryId = UUID.randomUUID()
    private val today = LocalDate.of(2030, 6, 15)
    private val taxRateLookupFixture = TaxRateLookupFixture()
    private val taxRateLookup = taxRateLookupFixture.taxRateLookup

    @Test
    fun `only the open rate of the same tax type and category that started earlier is found`() {
        val openRate = taxRate("Open", today.minusDays(5), null, orgTaxTypeCategoryId = standardCategoryId)
        taxRateLookupFixture.holding(
            openRate,
            taxRate("Ended", today.minusDays(50), today.minusDays(10), orgTaxTypeCategoryId = standardCategoryId),
            taxRate("Other category", today.minusDays(5), null, orgTaxTypeCategoryId = reducedCategoryId),
            taxRate("Other tax type", today.minusDays(5), null, UUID.randomUUID(), standardCategoryId)
        )

        assertEquals(openRate, findOpenRate(standardCategoryId, today.plusDays(1)))
        assertNull(findOpenRate(standardCategoryId, today.minusDays(5)))
    }

    @Test
    fun `a rate is found by its id`() {
        val rate = taxRate("State", today, null)
        val taxRateEntity = taxRateLookupFixture.taxRateMapper.toEntity(rate)
        `when`(taxRateLookupFixture.taxRateRepository.findById(rate.id)).thenReturn(Optional.of(taxRateEntity))

        assertEquals(rate.id, taxRateLookup.findById(rate.id)?.id)
        assertNull(taxRateLookup.findById(UUID.randomUUID()))
    }

    @Test
    fun `an open rate is found by an equivalent name unless it is excluded or belongs to another tax type`() {
        val levy = taxRate("Levy", today, null, orgTaxTypeCategoryId = standardCategoryId)
        taxRateLookupFixture.holding(
            taxRate("Levy", today.minusDays(30), today.minusDays(1)),
            taxRate("Levy", today, null, UUID.randomUUID()),
            levy
        )

        assertEquals(levy, loadedRates().findOpenRateWithName(" LEVY ", null))
        assertNull(loadedRates().findOpenRateWithName("Levy", levy.id))
        assertNull(loadedRates().findOpenRateWithName("Other", null))
    }

    @Test
    fun `rates are overlapping only within the same category, inside the dates and when not excluded`() {
        val overlapping = taxRate("State", today, today.plusDays(10), orgTaxTypeCategoryId = standardCategoryId)
        taxRateLookupFixture.holding(
            overlapping,
            taxRate("Other category", today, today.plusDays(10), orgTaxTypeCategoryId = reducedCategoryId),
            taxRate("Earlier", today.minusDays(20), today.minusDays(1), orgTaxTypeCategoryId = standardCategoryId)
        )

        assertEquals(
            listOf(overlapping),
            loadedRates().findOverlappingRates(standardCategoryId, today, null, null)
        )
        val ratesExcludingTheOverlappingOne = loadedRates()
            .findOverlappingRates(standardCategoryId, today, null, overlapping.id)
        assertEquals(emptyList<TaxRateDto>(), ratesExcludingTheOverlappingOne)
    }

    @Test
    fun `whether another rate of the category covers a day is answered by the repository`() {
        val excludedRateId = UUID.randomUUID()
        `when`(taxRateLookupFixture.taxRateRepository.existsRateInForceOn(standardCategoryId, today, excludedRateId))
            .thenReturn(true)

        assertEquals(true, taxRateLookup.hasRateInForceOn(standardCategoryId, today, excludedRateId))
        assertEquals(false, taxRateLookup.hasRateInForceOn(standardCategoryId, today.plusDays(1), excludedRateId))
    }

    private fun findOpenRate(categoryId: UUID?, startDate: LocalDate) =
        loadedRates().findOpenRate(categoryId, startDate)

    private fun loadedRates() = taxRateLookup.loadRatesOf(orgJurisdictionTaxTypeId)

    private fun taxRate(
        name: String,
        startDate: LocalDate,
        endDate: LocalDate?,
        parentId: UUID = orgJurisdictionTaxTypeId,
        orgTaxTypeCategoryId: UUID? = null
    ) = TaxRateTestSupport.taxRateDto(parentId, name, startDate, endDate, orgTaxTypeCategoryId)
}
