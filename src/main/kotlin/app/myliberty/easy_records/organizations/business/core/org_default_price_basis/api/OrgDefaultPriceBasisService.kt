package app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.OrgDefaultPriceBasisEntity
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.OrgDefaultPriceBasisMapper
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.OrgDefaultPriceBasisRepository
import app.myliberty.easy_records.platform.business.module.api.ModuleResolver
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.time.LocalDate

@Service
@TransactionalOnOrganizationSchema
class OrgDefaultPriceBasisService(
    private val orgDefaultPriceBasisRepository: OrgDefaultPriceBasisRepository,
    private val orgDefaultPriceBasisMapper: OrgDefaultPriceBasisMapper,
    private val moduleResolver: ModuleResolver
) {

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun getCards(): List<OrgPricingCardDto> {
        val today = DateTimes.Local.Now.organization()
        return pairsOf(heldModules()).map { (module, direction) ->
            val rows = orgDefaultPriceBasisRepository.findAllByModuleAndDirection(module, direction)
                .sortedByDescending { it.startDate }
                .map { toRowDto(it, today) }
            val current = rows.find { it.status == OrgDefaultPriceBasisStatus.ACTIVE }
            OrgPricingCardDto(
                module = module,
                direction = direction,
                heading = headingOf(direction),
                currentPriceBasis = current?.priceBasis,
                currentSince = current?.startDate,
                rows = rows
            )
        }
    }

    fun change(insertDto: OrgDefaultPriceBasisInsertDto): OrgPricingCardDto {
        if (insertDto.module !in heldModules())
            throw LibertyGenericException("The ${insertDto.module.label} module is not active for this organization")
        if ((insertDto.module to insertDto.direction) !in pairsOf(setOf(insertDto.module)))
            throw LibertyGenericException("${insertDto.module.label} has no prices in that direction")

        val existingRows = orgDefaultPriceBasisRepository.findAllByModuleAndDirection(insertDto.module, insertDto.direction)
        val refused = existingRows.filter {
            !it.startDate.isBefore(insertDto.startDate) || isClosedOnOrAfter(it, insertDto.startDate)
        }
        if (refused.isNotEmpty())
            throw LibertyGenericException("A price basis already covers dates on or after the start date")
        existingRows.filter { it.endDate == null }.forEach { it.endDate = insertDto.startDate.minusDays(1) }
        orgDefaultPriceBasisRepository.saveAllAndFlush(existingRows)
        orgDefaultPriceBasisRepository.save(orgDefaultPriceBasisMapper.toEntity(insertDto))
        return getCards().first { it.module == insertDto.module && it.direction == insertDto.direction }
    }

    fun seedForGrantedModule(module: Module, grantDate: LocalDate) {
        pairsOf(setOf(module)).forEach { (pairModule, direction) ->
            if (orgDefaultPriceBasisRepository.findAllByModuleAndDirection(pairModule, direction).isNotEmpty()) return@forEach
            orgDefaultPriceBasisRepository.save(OrgDefaultPriceBasisEntity(pairModule, direction, PriceBasis.INCLUDES_TAX, grantDate))
        }
    }

    private fun isClosedOnOrAfter(row: OrgDefaultPriceBasisEntity, startDate: LocalDate): Boolean =
        row.endDate != null && !row.endDate!!.isBefore(startDate)

    private fun heldModules(): Set<Module> =
        moduleResolver.grantsOf(SessionContextProvider.getOrganizationId()).map { it.module }.toSet()

    private fun pairsOf(modules: Set<Module>): List<Pair<Module, TaxDirection>> =
        TaxTrigger.entries
            .filter { it.owningModule in modules }
            .map { it.owningModule to it.direction }
            .distinct()
            .sortedBy { it.first.ordinal }

    private fun headingOf(direction: TaxDirection): String = when (direction) {
        TaxDirection.OUTPUT -> "Prices you charge"
        TaxDirection.INPUT -> "Prices you pay"
    }

    private fun toRowDto(entity: OrgDefaultPriceBasisEntity, today: LocalDate): OrgDefaultPriceBasisRowDto {
        val status = when {
            entity.startDate.isAfter(today) -> OrgDefaultPriceBasisStatus.UPCOMING
            entity.endDate != null && entity.endDate!!.isBefore(today) -> OrgDefaultPriceBasisStatus.ENDED
            else -> OrgDefaultPriceBasisStatus.ACTIVE
        }
        return OrgDefaultPriceBasisRowDto(requireNotNull(entity.id), entity.priceBasis, entity.startDate, entity.endDate, status)
    }
}
