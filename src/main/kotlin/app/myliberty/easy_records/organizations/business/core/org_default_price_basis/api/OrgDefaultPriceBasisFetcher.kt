package app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.OrgDefaultPriceBasisMapper
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.OrgDefaultPriceBasisRepository
import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import org.springframework.stereotype.Service
import java.time.LocalDate

@Service
@TransactionalOnOrganizationSchema(readOnly = true)
class OrgDefaultPriceBasisFetcher(
    private val orgDefaultPriceBasisRepository: OrgDefaultPriceBasisRepository,
    private val orgDefaultPriceBasisMapper: OrgDefaultPriceBasisMapper
) {

    /** An organization with no row covering the date reads prices as including tax, the same default a grant seeds. */
    fun resolve(module: Module, direction: TaxDirection, date: LocalDate): PriceBasis =
        orgDefaultPriceBasisRepository.findAllByModuleAndDirection(module, direction)
            .map { orgDefaultPriceBasisMapper.toDto(it) }
            .find { !it.startDate.isAfter(date) && (it.endDate == null || !it.endDate.isBefore(date)) }
            ?.priceBasis
            ?: PriceBasis.INCLUDES_TAX
}
