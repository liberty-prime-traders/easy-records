package app.myliberty.easy_records.locations.business.core.tax_entry

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter
class TaxEntryPriceBasisConverter : EnumConverter<PriceBasis>(PriceBasis::class.java)
