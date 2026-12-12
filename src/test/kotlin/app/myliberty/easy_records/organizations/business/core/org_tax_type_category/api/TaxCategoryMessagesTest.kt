package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategoryReferenceKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TaxCategoryMessagesTest {

    private val productNoun = "product"

    @Test
    fun `ending a rate names the tax type and joins the references with and`() {
        val message = TaxCategoryMessages.rateEndRefused(
            TaxCategory.REDUCED,
            "Kenya - VAT",
            listOf(
                TaxCategoryReferenceSummary(TaxCategoryReferenceKind.DEFAULT, 1),
                TaxCategoryReferenceSummary(TaxCategoryReferenceKind.OVERRIDE, 14, productNoun)
            )
        )

        assertEquals(
            "You can't end this rate yet. It is the only open Reduced rate for Kenya - VAT, and Reduced is still used by " +
                "1 default and 14 products. Move those to another tax category first.",
            message
        )
    }

    @Test
    fun `three references are joined with commas and a final and`() {
        val message = TaxCategoryMessages.rateEndRefused(
            TaxCategory.STANDARD,
            "Kenya - VAT",
            listOf(
                TaxCategoryReferenceSummary(TaxCategoryReferenceKind.DEFAULT, 2),
                TaxCategoryReferenceSummary(TaxCategoryReferenceKind.OVERRIDE, 1, productNoun),
                TaxCategoryReferenceSummary(TaxCategoryReferenceKind.RATE, 3)
            )
        )

        assertEquals(
            "You can't end this rate yet. It is the only open Standard rate for Kenya - VAT, and Standard is still used by " +
                "2 defaults, 1 product and 3 tax rates. Move those to another tax category first.",
            message
        )
    }

    @Test
    fun `removal lists each organization with only the kinds it still holds`() {
        val message = TaxCategoryMessages.removalRefused(
            mapOf(
                TaxCategory.REDUCED to listOf(
                    "Liberty" to listOf(
                        TaxCategoryReferenceSummary(TaxCategoryReferenceKind.DEFAULT, 1),
                        TaxCategoryReferenceSummary(TaxCategoryReferenceKind.OVERRIDE, 14, productNoun),
                        TaxCategoryReferenceSummary(TaxCategoryReferenceKind.RATE, 2)
                    )
                )
            )
        )

        assertEquals(
            "Reduced is still in use. Liberty: 1 default, 14 products, 2 tax rates. " +
                "Ask these organizations to move off it first.",
            message
        )
    }

    @Test
    fun `removal of several categories uses the plural request`() {
        val message = TaxCategoryMessages.removalRefused(
            mapOf(
                TaxCategory.REDUCED to listOf("Liberty" to listOf(TaxCategoryReferenceSummary(TaxCategoryReferenceKind.RATE, 1))),
                TaxCategory.EXEMPT to listOf(
                    "Liberty" to listOf(TaxCategoryReferenceSummary(TaxCategoryReferenceKind.DEFAULT, 2)),
                    "Acme" to listOf(TaxCategoryReferenceSummary(TaxCategoryReferenceKind.OVERRIDE, 1, productNoun))
                )
            )
        )

        assertEquals(
            "Reduced is still in use. Liberty: 1 tax rate. Exempt is still in use. Liberty: 2 defaults; Acme: 1 product. " +
                "Ask these organizations to move off them first.",
            message
        )
    }
}
