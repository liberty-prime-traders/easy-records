package app.myliberty.easy_records.platform.business.tax_type.api

import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.TaxApplicationLevelLock
import app.myliberty.easy_records.platform.business.tax_type.TaxCategorySetPropagator
import app.myliberty.easy_records.platform.business.tax_type.TaxTypeCache
import app.myliberty.easy_records.platform.business.tax_type.TaxTypeMapper
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

class TaxTypeServiceCategoryRulesTest {

    private val taxTypeCache = mock(TaxTypeCache::class.java)
    private val taxApplicationLevelLock = mock(TaxApplicationLevelLock::class.java)
    private val taxCategorySetPropagator = mock(TaxCategorySetPropagator::class.java)
    private val taxTypeService = TaxTypeService(
        taxTypeMapper = mock(TaxTypeMapper::class.java),
        taxTypeCache = taxTypeCache,
        jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java),
        taxCategorySetPropagator = taxCategorySetPropagator,
        taxApplicationLevelLock = taxApplicationLevelLock
    )

    @Test
    fun `a transaction level tax type is created with no tax categories`() {
        `when`(taxTypeCache.getAll()).thenReturn(emptyList())
        `when`(taxTypeCache.create(any())).thenReturn(taxType(TaxApplicationLevel.TRANSACTION, emptySet()))

        taxTypeService.create(insertDto(TaxApplicationLevel.TRANSACTION, emptySet()))

        verify(taxTypeCache).create(any())
    }

    @Test
    fun `tax categories are refused on a transaction level tax type`() {
        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxTypeService.create(insertDto(TaxApplicationLevel.TRANSACTION, setOf(TaxCategory.STANDARD)))
        }

        assertEquals("A transaction-level tax type does not use tax categories", refusal.message)
    }

    @Test
    fun `a line item tax type needs at least one tax category`() {
        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxTypeService.create(insertDto(TaxApplicationLevel.LINE_ITEM, emptySet()))
        }

        assertEquals("At least one tax category is required", refusal.message)
    }

    @Test
    fun `changing the application level is refused while an organization has the tax type`() {
        val existing = taxType(TaxApplicationLevel.LINE_ITEM, setOf(TaxCategory.STANDARD))
        `when`(taxTypeCache.getAll()).thenReturn(listOf(existing))
        doThrow(LibertyGenericException("Levy is in use by Acme, so its application level cannot be changed"))
            .`when`(taxApplicationLevelLock).requireNoOrgTaxTypes(existing.id, existing.name)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxTypeService.update(
                TaxTypeUpdateDto(id = existing.id, taxApplicationLevel = Optional.of(TaxApplicationLevel.TRANSACTION))
            )
        }

        assertEquals("Levy is in use by Acme, so its application level cannot be changed", refusal.message)
        verify(taxTypeCache, never()).save(any())
    }

    @Test
    fun `moving to the transaction level without a set empties the supported tax categories`() {
        val existing = taxType(TaxApplicationLevel.LINE_ITEM, setOf(TaxCategory.STANDARD, TaxCategory.REDUCED))
        `when`(taxTypeCache.getAll()).thenReturn(listOf(existing))
        `when`(taxTypeCache.save(any())).thenReturn(existing)

        taxTypeService.update(
            TaxTypeUpdateDto(id = existing.id, taxApplicationLevel = Optional.of(TaxApplicationLevel.TRANSACTION))
        )

        val savedTaxType = ArgumentCaptor.forClass(TaxTypeDto::class.java)
        verify(taxTypeCache).save(savedTaxType.capture())
        assertEquals(TaxApplicationLevel.TRANSACTION, savedTaxType.value.taxApplicationLevel)
        assertEquals(emptySet<TaxCategory>(), savedTaxType.value.supportedTaxCategories)
    }

    @Test
    fun `moving off the transaction level needs a tax category in the same request`() {
        val existing = taxType(TaxApplicationLevel.TRANSACTION, emptySet())
        `when`(taxTypeCache.getAll()).thenReturn(listOf(existing))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxTypeService.update(
                TaxTypeUpdateDto(id = existing.id, taxApplicationLevel = Optional.of(TaxApplicationLevel.LINE_ITEM))
            )
        }

        assertEquals("At least one tax category is required", refusal.message)
    }

    @Test
    fun `tax categories are refused when an update leaves a tax type at the transaction level`() {
        val existing = taxType(TaxApplicationLevel.TRANSACTION, emptySet())
        `when`(taxTypeCache.getAll()).thenReturn(listOf(existing))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxTypeService.update(
                TaxTypeUpdateDto(id = existing.id, supportedTaxCategories = Optional.of(setOf(TaxCategory.STANDARD)))
            )
        }

        assertEquals("A transaction-level tax type does not use tax categories", refusal.message)
    }

    @Test
    fun `an update that keeps the application level never consults the organizations`() {
        val existing = taxType(TaxApplicationLevel.LINE_ITEM, setOf(TaxCategory.STANDARD))
        `when`(taxTypeCache.getAll()).thenReturn(listOf(existing))
        `when`(taxTypeCache.save(any())).thenReturn(existing)

        taxTypeService.update(TaxTypeUpdateDto(id = existing.id, description = Optional.of("Levy on sales")))

        verifyNoInteractions(taxApplicationLevelLock)
    }

    private fun insertDto(taxApplicationLevel: TaxApplicationLevel, supportedTaxCategories: Set<TaxCategory>) =
        TaxTypeInsertDto(
            name = "Levy",
            calculationMethod = TaxCalculationMethod.PERCENTAGE,
            taxRecoveryType = TaxRecoveryType.RECOVERABLE,
            taxApplicationLevel = taxApplicationLevel,
            supportedTaxCategories = supportedTaxCategories
        )

    private fun taxType(taxApplicationLevel: TaxApplicationLevel, supportedTaxCategories: Set<TaxCategory>) =
        TaxTypeDto(
            id = UUID.randomUUID(),
            createdById = UUID.randomUUID(),
            createdOn = OffsetDateTime.now(),
            referenceNumber = "TT000001",
            name = "Levy",
            calculationMethod = TaxCalculationMethod.PERCENTAGE,
            taxRecoveryType = TaxRecoveryType.RECOVERABLE,
            taxApplicationLevel = taxApplicationLevel,
            supportedTaxCategories = supportedTaxCategories
        )
}
