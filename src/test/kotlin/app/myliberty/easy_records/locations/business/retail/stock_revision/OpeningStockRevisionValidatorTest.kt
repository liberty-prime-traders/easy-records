package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductUnitRequestDto
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockDeclarationDto
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockDeclarationFetcher
import app.myliberty.easy_records.locations.business.retail.stock.api.read.CurrentOpeningStockLayerDto
import app.myliberty.easy_records.locations.business.retail.stock.api.read.CurrentOpeningStockLayerFetcher
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.OpeningStockRevisionRequest
import app.myliberty.easy_records.organizations.business.core.fiscal_period.api.FiscalPeriodService
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

class OpeningStockRevisionValidatorTest {

    private val openingStockDeclarationFetcher = mock(OpeningStockDeclarationFetcher::class.java)
    private val currentOpeningStockLayerFetcher = mock(CurrentOpeningStockLayerFetcher::class.java)
    private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java)
    private val locationProductService = mock(LocationProductService::class.java)
    private val fiscalPeriodService = mock(FiscalPeriodService::class.java)
    private val openingStockRevisionValidator = OpeningStockRevisionValidator(
        openingStockDeclarationFetcher,
        currentOpeningStockLayerFetcher,
        locationProductDataFetcher,
        locationProductService,
        fiscalPeriodService,
    )

    private val openingStockId = UUID.randomUUID()
    private val locationProductId = UUID.randomUUID()
    private val unitId = UUID.randomUUID()
    private val stockEntryId = UUID.randomUUID()
    private val unitRequest = LocationProductUnitRequestDto(locationProductId, unitId)

    @BeforeEach
    fun setUp() {
        SessionContextProvider.setSession(
            SessionContext(
                organization = OrgSession(id = UUID.randomUUID(), schemaName = "org-a", timezone = "UTC"),
                location = LocationSession(id = UUID.randomUUID(), schemaName = "loc-1")
            )
        )
        `when`(openingStockDeclarationFetcher.getById(openingStockId))
            .thenReturn(OpeningStockDeclarationDto(openingStockId, "OPST000001", locationProductId))
        `when`(fiscalPeriodService.findOpenForDate(any(LocalDate::class.java) ?: LocalDate.EPOCH))
            .thenReturn(UUID.randomUUID())
        `when`(locationProductDataFetcher.getStorageUnitsByRequest(listOf(unitRequest)))
            .thenReturn(mapOf(unitRequest to 1L))
        `when`(currentOpeningStockLayerFetcher.requireByDocumentReference("OPST000001")).thenReturn(
            CurrentOpeningStockLayerDto(
                stockEntryId = stockEntryId,
                documentReference = "OPST000001",
                storageBatchSize = BigDecimal("10"),
                batchCost = BigDecimal("100.00"),
                unitId = unitId,
                storageUnitsPerUserProvidedUnit = 1L,
            )
        )
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    private fun request(quantity: String, unitCost: String) = OpeningStockRevisionRequest(
        openingStockId = openingStockId,
        userProvidedQuantity = PositiveUserProvidedQuantity.of(BigDecimal(quantity)),
        quantityUnitId = unitId,
        unitCost = PositiveMoney.of(BigDecimal(unitCost)),
        reason = "Recounted",
    )

    @Test
    fun `a revision with the same quantity, unit and cost is rejected as nothing to revise`() {
        val validation = openingStockRevisionValidator.validate(request("10", "10.00"))

        val rejected = assertInstanceOf(OpeningStockRevisionValidation.Rejected::class.java, validation)
        assertEquals("There is nothing to revise.", rejected.problems.single().effect)
    }

    @Test
    fun `a changed quantity is accepted with the previous and replacement figures`() {
        val validation = openingStockRevisionValidator.validate(request("8", "10.00"))

        val accepted = assertInstanceOf(OpeningStockRevisionValidation.Accepted::class.java, validation)
        val validated = accepted.validatedOpeningStockRevision
        assertEquals(stockEntryId, validated.stockEntryBeingRevisedId)
        assertEquals(BigDecimal("100.00"), validated.previousTotalCost)
        assertEquals(BigDecimal("80.00"), validated.replacementTotalCost)
        assertEquals(BigDecimal("-2"), validated.storageQuantityChange.toStorageQuantity().stripTrailingZeros())
    }

    @Test
    fun `a changed cost alone is accepted`() {
        val validation = openingStockRevisionValidator.validate(request("10", "12.00"))

        assertInstanceOf(OpeningStockRevisionValidation.Accepted::class.java, validation)
    }

    @Test
    fun `a closed fiscal period is reported as a blocking problem`() {
        `when`(fiscalPeriodService.findOpenForDate(any(LocalDate::class.java) ?: LocalDate.EPOCH)).thenReturn(null)

        val validation = openingStockRevisionValidator.validate(request("8", "10.00"))

        assertInstanceOf(OpeningStockRevisionValidation.Rejected::class.java, validation)
    }

    @Test
    fun `an inactive product is reported as a blocking problem`() {
        doThrow(LibertyGenericException("Inactive products are not allowed")).`when`(locationProductService)
            .guardAllActive(listOf(locationProductId))

        val validation = openingStockRevisionValidator.validate(request("8", "10.00"))

        val rejected = assertInstanceOf(OpeningStockRevisionValidation.Rejected::class.java, validation)
        assertEquals("The product is not active.", rejected.problems.single().description)
    }
}
