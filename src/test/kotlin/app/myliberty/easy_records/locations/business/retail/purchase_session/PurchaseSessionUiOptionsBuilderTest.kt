package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class PurchaseSessionUiOptionsBuilderTest {

  @Test
  fun `a mutable linked session allows all actions and blocks order when lines are missing or not positive`() {
    val linkedId = UUID.randomUUID()
    val inactiveProductId = UUID.randomUUID()
    val session = purchaseSession(
      purchaseId = linkedId,
      lines = listOf(
        purchaseSessionLine(locationProductId = inactiveProductId, unitCost = "0.00"),
      ),
    )

    val options = PurchaseSessionUiOptionsBuilder.build(
      session = session,
      inactiveLocationProductIds = setOf(inactiveProductId),
      showActiveUserWarning = true,
    )

    assertTrue(options.canAddLines)
    assertTrue(options.canEditLines)
    assertTrue(options.canChangeSupplier)
    assertTrue(options.canSaveDraft)
    assertTrue(options.canPlaceOrder)
    assertTrue(options.canCopyPurchase)
    assertTrue(options.showActiveUserWarning)
    assertEquals(
      listOf("P-1 - Milk is no longer active. Remove it or make it active under Products."),
      options.saveDraftBlockers,
    )
    assertEquals(
      listOf(
        "Enter a cost greater than zero for every line before placing the order.",
        "P-1 - Milk is no longer active. Remove it or make it active under Products.",
      ),
      options.placeOrderBlockers,
    )
  }

  @Test
  fun `an empty new session reports the missing line blocker and cannot be copied`() {
    val session = purchaseSession(lines = emptyList())

    val options = PurchaseSessionUiOptionsBuilder.build(session, emptySet(), false)

    assertFalse(options.canCopyPurchase)
    assertEquals(
      listOf("Add at least one product before placing the order."),
      options.placeOrderBlockers,
    )
    assertTrue(options.saveDraftBlockers.isEmpty())
  }

  @Test
  fun `a non-draft session allows no mutations`() {
    val session = purchaseSession(
      purchaseId = UUID.randomUUID(),
      status = PurchaseStatus.ORDERED,
      lines = listOf(purchaseSessionLine(unitCost = "0.00")),
    )

    val options = PurchaseSessionUiOptionsBuilder.build(session, emptySet(), false)

    assertFalse(options.canAddLines)
    assertFalse(options.canEditLines)
    assertFalse(options.canChangeSupplier)
    assertFalse(options.canSaveDraft)
    assertFalse(options.canPlaceOrder)
    assertTrue(options.canCopyPurchase)
    assertTrue(options.saveDraftBlockers.isEmpty())
    assertTrue(options.placeOrderBlockers.isEmpty())
  }
}
