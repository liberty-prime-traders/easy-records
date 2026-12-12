package app.myliberty.easy_records.organizations.business.core.org_default_price_basis

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter
class OrgDefaultPriceBasisModuleConverter : EnumConverter<Module>(Module::class.java)

@Converter
class OrgDefaultPriceBasisDirectionConverter : EnumConverter<TaxDirection>(TaxDirection::class.java)

@Converter
class PriceBasisConverter : EnumConverter<PriceBasis>(PriceBasis::class.java)
