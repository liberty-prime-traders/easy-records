package app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.OrgDefaultPriceBasisEntity
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.OrgDefaultPriceBasisMapperImpl
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.OrgDefaultPriceBasisRepository
import app.myliberty.easy_records.platform.business.module.api.ModuleGrant
import app.myliberty.easy_records.platform.business.module.api.ModuleResolver
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@WithDefaultOrganizationSession
class OrgDefaultPriceBasisServiceTest {

    private val orgDefaultPriceBasisRepository = mock(OrgDefaultPriceBasisRepository::class.java)
    private val moduleResolver = mock(ModuleResolver::class.java)
    private val orgDefaultPriceBasisService = OrgDefaultPriceBasisService(
        orgDefaultPriceBasisRepository = orgDefaultPriceBasisRepository,
        orgDefaultPriceBasisMapper = OrgDefaultPriceBasisMapperImpl(),
        moduleResolver = moduleResolver
    )

    private fun holdingModules(vararg modules: Module) {
        `when`(moduleResolver.grantsOf(any())).thenReturn(modules.map {
            ModuleGrant(it, null, OffsetDateTime.now(), UUID.randomUUID(), null, null)
        })
    }

    private fun salesRow(startDate: LocalDate, endDate: LocalDate?) =
        OrgDefaultPriceBasisEntity(Module.SALES, TaxDirection.OUTPUT, PriceBasis.INCLUDES_TAX, startDate, endDate)
            .also { it.id = UUID.randomUUID() }

    @Test
    fun `changing the setting ends the active row the day before the new start date`() {
        holdingModules(Module.SALES)
        val activeRow = salesRow(LocalDate.of(2026, 1, 1), null)
        `when`(orgDefaultPriceBasisRepository.findAllByModuleAndDirection(Module.SALES, TaxDirection.OUTPUT))
            .thenReturn(listOf(activeRow))

        orgDefaultPriceBasisService.change(
            OrgDefaultPriceBasisInsertDto(Module.SALES, TaxDirection.OUTPUT, PriceBasis.EXCLUDES_TAX, LocalDate.of(2027, 1, 1))
        )

        assertEquals(LocalDate.of(2026, 12, 31), activeRow.endDate)
    }

    @Test
    fun `a change that starts on or before an existing row is refused`() {
        holdingModules(Module.SALES)
        val activeRow = salesRow(LocalDate.of(2026, 1, 1), null)
        `when`(orgDefaultPriceBasisRepository.findAllByModuleAndDirection(Module.SALES, TaxDirection.OUTPUT))
            .thenReturn(listOf(activeRow))

        assertThrows(LibertyGenericException::class.java) {
            orgDefaultPriceBasisService.change(
                OrgDefaultPriceBasisInsertDto(Module.SALES, TaxDirection.OUTPUT, PriceBasis.EXCLUDES_TAX, LocalDate.of(2026, 1, 1))
            )
        }

        verify(orgDefaultPriceBasisRepository, never()).save(any(OrgDefaultPriceBasisEntity::class.java))
    }

    @Test
    fun `a module the organization does not hold cannot be changed`() {
        holdingModules(Module.INVENTORY_MANAGEMENT)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgDefaultPriceBasisService.change(
                OrgDefaultPriceBasisInsertDto(Module.SALES, TaxDirection.OUTPUT, PriceBasis.EXCLUDES_TAX, LocalDate.of(2027, 1, 1))
            )
        }

        assertEquals("The Sales module is not active for this organization", refusal.message)
    }

    @Test
    fun `a direction the module has no prices in is refused`() {
        holdingModules(Module.SALES)

        assertThrows(LibertyGenericException::class.java) {
            orgDefaultPriceBasisService.change(
                OrgDefaultPriceBasisInsertDto(Module.SALES, TaxDirection.INPUT, PriceBasis.EXCLUDES_TAX, LocalDate.of(2027, 1, 1))
            )
        }
    }

    @Test
    fun `granting a module seeds an including-tax row from the grant date`() {
        `when`(orgDefaultPriceBasisRepository.findAllByModuleAndDirection(Module.INVENTORY_MANAGEMENT, TaxDirection.INPUT))
            .thenReturn(emptyList())

        orgDefaultPriceBasisService.seedForGrantedModule(Module.INVENTORY_MANAGEMENT, LocalDate.of(2026, 12, 11))

        val savedCaptor = org.mockito.ArgumentCaptor.forClass(OrgDefaultPriceBasisEntity::class.java)
        verify(orgDefaultPriceBasisRepository).save(savedCaptor.capture())
        assertEquals(PriceBasis.INCLUDES_TAX, savedCaptor.value.priceBasis)
        assertEquals(LocalDate.of(2026, 12, 11), savedCaptor.value.startDate)
        assertEquals(TaxDirection.INPUT, savedCaptor.value.direction)
    }

    @Test
    fun `granting a module again creates nothing when a row already exists`() {
        `when`(orgDefaultPriceBasisRepository.findAllByModuleAndDirection(Module.SALES, TaxDirection.OUTPUT))
            .thenReturn(listOf(salesRow(LocalDate.of(2026, 1, 1), null)))

        orgDefaultPriceBasisService.seedForGrantedModule(Module.SALES, LocalDate.of(2026, 12, 11))

        verify(orgDefaultPriceBasisRepository, never()).save(any(OrgDefaultPriceBasisEntity::class.java))
    }
}
