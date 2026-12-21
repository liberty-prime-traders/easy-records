package app.myliberty.easy_records.platform.business.tax_type.api

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class PlatformTaxTypeDtoTest {

    @Test
    fun `a transaction level tax type applies to the whole transaction`() {
        assertTrue(platformTaxType(TaxApplicationLevel.TRANSACTION).appliesToWholeTransaction())
    }

    @Test
    fun `a line item tax type does not apply to the whole transaction`() {
        assertFalse(platformTaxType(TaxApplicationLevel.LINE_ITEM).appliesToWholeTransaction())
    }

    private fun platformTaxType(taxApplicationLevel: TaxApplicationLevel) = PlatformTaxTypeDto(
        id = UUID.randomUUID(),
        label = "Kenya - VAT",
        taxRecoveryType = TaxRecoveryType.RECOVERABLE,
        taxApplicationLevel = taxApplicationLevel,
        supportedTaxCategories = emptySet()
    )
}
