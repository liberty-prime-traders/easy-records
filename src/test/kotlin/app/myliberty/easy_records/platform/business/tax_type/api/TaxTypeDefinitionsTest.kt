package app.myliberty.easy_records.platform.business.tax_type.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TaxTypeDefinitionsTest {

    @Test
    fun `a defined tax type reports the categories of its definition`() {
        assertEquals(TaxCategory.entries.toSet(), TaxTypeDefinitions.supportedCategoriesOf(TaxTypeCode.VAT, TaxApplicationLevel.LINE_ITEM))
        assertTrue(TaxTypeDefinitions.supportedCategoriesOf(TaxTypeCode.TOT, TaxApplicationLevel.TRANSACTION).isEmpty())
    }

    @Test
    fun `the definition wins over the level it is asked with`() {
        assertTrue(TaxTypeDefinitions.supportedCategoriesOf(TaxTypeCode.TOT, TaxApplicationLevel.LINE_ITEM).isEmpty())
    }

    @Test
    fun `a code with no definition supports every category at line item level`() {
        assertEquals(TaxCategory.entries.toSet(), TaxTypeDefinitions.supportedCategoriesOf(TaxTypeCode.GST, TaxApplicationLevel.LINE_ITEM))
    }

    @Test
    fun `a code with no definition supports no category at transaction level`() {
        assertTrue(TaxTypeDefinitions.supportedCategoriesOf(TaxTypeCode.LEVY, TaxApplicationLevel.TRANSACTION).isEmpty())
    }

    @Test
    fun `a transaction level definition with categories is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            definition(TaxApplicationLevel.TRANSACTION, setOf(TaxCategory.STANDARD))
        }
    }

    @Test
    fun `a line item definition without categories is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            definition(TaxApplicationLevel.LINE_ITEM, emptySet())
        }
    }

    @Test
    fun `a transaction level definition without categories is accepted`() {
        val accepted = definition(TaxApplicationLevel.TRANSACTION, emptySet())

        assertTrue(accepted.supportedCategories.isEmpty())
    }

    @Test
    fun `a line item definition with categories is accepted`() {
        val accepted = definition(TaxApplicationLevel.LINE_ITEM, setOf(TaxCategory.STANDARD))

        assertEquals(setOf(TaxCategory.STANDARD), accepted.supportedCategories)
    }

    @Test
    fun `a defined transaction level code stays empty and a defined line item code stays full when asked at the other level`() {
        assertEquals(TaxCategory.entries.toSet(), TaxTypeDefinitions.supportedCategoriesOf(TaxTypeCode.VAT, TaxApplicationLevel.TRANSACTION))
        assertTrue(TaxTypeDefinitions.supportedCategoriesOf(TaxTypeCode.TOT, TaxApplicationLevel.TRANSACTION).isEmpty())
    }

    @Test
    fun `the shipped definitions satisfy the level and category rule`() {
        assertEquals(listOf(TaxTypeCode.VAT, TaxTypeCode.TOT), TaxTypeDefinitions.all.map { it.code })
    }

    @Test
    fun `the shipped definitions carry their name, description and triggers`() {
        assertEquals("VAT", TaxTypeDefinitions.VAT.name)
        assertEquals("Value added tax", TaxTypeDefinitions.VAT.description)
        assertEquals(setOf(TaxTrigger.SALE, TaxTrigger.DELIVERY), TaxTypeDefinitions.VAT.taxTriggers)
        assertEquals("TOT", TaxTypeDefinitions.TOT.name)
        assertEquals("Turnover tax", TaxTypeDefinitions.TOT.description)
        assertEquals(setOf(TaxTrigger.SALE), TaxTypeDefinitions.TOT.taxTriggers)
    }

    private fun definition(taxApplicationLevel: TaxApplicationLevel, supportedCategories: Set<TaxCategory>) = TaxTypeDefinition(
        code = TaxTypeCode.GST,
        name = "GST",
        description = "Goods and services tax",
        calculationMethod = TaxCalculationMethod.PERCENTAGE,
        taxRecoveryType = TaxRecoveryType.RECOVERABLE,
        taxApplicationLevel = taxApplicationLevel,
        taxTriggers = setOf(TaxTrigger.SALE),
        supportedCategories = supportedCategories
    )
}
