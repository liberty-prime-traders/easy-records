package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale_adjustment.api.PriceAdjustmentMethod
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionAdjustment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentDirection
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentReasonService
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.SystemAdjustmentReason
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

class SaleSessionLineAdjustmentReconcilerTest {

    private val priceOverrideReasonId = UUID.randomUUID()
    private val adjustmentReasonService = mock(AdjustmentReasonService::class.java).also {
        `when`(it.getSystemReasonId(SystemAdjustmentReason.PRICE_OVERRIDE)).thenReturn(priceOverrideReasonId)
    }
    private val saleSessionLineAdjustmentReconciler = SaleSessionLineAdjustmentReconciler(
        priceOverrideReconciler = mock(PriceOverrideReconciler::class.java),
        adjustmentReasonService = adjustmentReasonService,
    )

    private val originalUnitId = UUID.randomUUID()
    private val changedUnitId = UUID.randomUUID()
    private val unitChangedLine = saleSessionLine(originalUnitId)
    private val unitKeptLine = saleSessionLine(originalUnitId)

    @Test
    fun `a line's adjustments are dropped when its unit changes, adjustments on other lines and on the order stay`() {
        val adjustmentOnChangedLine = percentageAdjustment(unitChangedLine)
        val adjustmentOnKeptLine = percentageAdjustment(unitKeptLine)
        val orderLevelAdjustment = percentageAdjustment(null)

        val reconciled = saleSessionLineAdjustmentReconciler.reconcile(
            preUpdateSaleAdjustments = listOf(adjustmentOnChangedLine, adjustmentOnKeptLine, orderLevelAdjustment),
            preUpdateSaleSessionLinesByKey = linesByKey(unitChangedLine, unitKeptLine),
            postUpdateSaleSessionLinesByKey = linesByKey(unitChangedLine.copy(unitId = changedUnitId), unitKeptLine),
            updates = listOf(update(unitChangedLine, changedUnitId), update(unitKeptLine, originalUnitId)),
        )

        assertEquals(listOf(adjustmentOnKeptLine, orderLevelAdjustment), reconciled)
    }

    @Test
    fun `a quantity-only update keeps every adjustment`() {
        val adjustmentOnLine = percentageAdjustment(unitKeptLine)

        val reconciled = saleSessionLineAdjustmentReconciler.reconcile(
            preUpdateSaleAdjustments = listOf(adjustmentOnLine),
            preUpdateSaleSessionLinesByKey = linesByKey(unitKeptLine),
            postUpdateSaleSessionLinesByKey = linesByKey(unitKeptLine),
            updates = listOf(update(unitKeptLine, originalUnitId)),
        )

        assertEquals(listOf(adjustmentOnLine), reconciled)
    }

    private fun linesByKey(vararg saleSessionLines: SaleSessionLine): Map<UUID, SaleSessionLine> =
        saleSessionLines.associateBy { it.identity.key() }

    private fun update(saleSessionLine: SaleSessionLine, unitId: UUID) = SaleSessionLineUpdateDto(
        identity = saleSessionLine.identity,
        userProvidedQuantity = PositiveUserProvidedQuantity.of(BigDecimal.ONE),
        unitId = unitId,
    )

    private fun saleSessionLine(unitId: UUID) = SaleSessionLine(
        identity = SessionIdentity.mintFreshIdentity(),
        locationProductId = UUID.randomUUID(),
        productLabel = "Rice",
        productPrintLabel = "Rice",
        userProvidedQuantity = BigDecimal.ONE,
        unitId = unitId,
        baseUnitId = UUID.randomUUID(),
        storageUnitsPerUserProvidedUnit = 1L,
        lineTotal = BigDecimal("10.00"),
        defaultSalePrice = BigDecimal("10.00"),
    )

    private fun percentageAdjustment(saleSessionLine: SaleSessionLine?) = SaleSessionAdjustment(
        identity = SessionIdentity.mintFreshIdentity(),
        relatedSaleLineIdentity = saleSessionLine?.identity,
        adjustmentReasonId = UUID.randomUUID(),
        direction = AdjustmentDirection.DISCOUNT,
        calculationMethod = PriceAdjustmentMethod.PERCENTAGE,
        value = BigDecimal("5"),
        note = null,
        approvedById = null,
    )
}
