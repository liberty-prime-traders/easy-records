package app.myliberty.easy_records.platform.business.tax_type.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TaxCategoryTest {

    @Test
    fun `every category has its own display label`() {
        assertEquals(
            mapOf(
                TaxCategory.STANDARD to "Standard",
                TaxCategory.REDUCED to "Reduced",
                TaxCategory.ZERO_RATED to "Zero-rated",
                TaxCategory.EXEMPT to "Exempt"
            ),
            TaxCategory.entries.associateWith { it.label }
        )
    }
}
