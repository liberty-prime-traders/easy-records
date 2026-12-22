package app.myliberty.easy_records.organizations.business.core.tax_rate

import java.util.UUID

sealed interface TaxRateCategoryScope {

    val orgTaxTypeCategoryId: UUID?

    data object WholeTransaction : TaxRateCategoryScope {
        override val orgTaxTypeCategoryId: UUID? = null
    }

    data class CategoryRow(override val orgTaxTypeCategoryId: UUID) : TaxRateCategoryScope
}
