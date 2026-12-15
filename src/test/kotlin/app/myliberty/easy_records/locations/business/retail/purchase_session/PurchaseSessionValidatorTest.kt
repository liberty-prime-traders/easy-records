package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionValidatorTest {

  private val purchaseSessionValidator = PurchaseSessionValidator()
  private val milkProductId = UUID.randomUUID()
  private val breadProductId = UUID.randomUUID()

  @Test
  fun `a session from the current location is allowed`() {
    assertDoesNotThrow {
      purchaseSessionValidator.guardLocation(
        purchaseSession(locationId = SessionContextProvider.getLocationId())
      )
    }
  }

  @Test
  fun `a session from another location is refused`() {
    val session = purchaseSession(locationId = testLocationId)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardLocation(session)
    }

    assertEquals(
      "Purchase session ${session.sessionId} belongs to another location",
      refusal.message,
    )
  }

  @Test
  fun `a non-draft session cannot be changed`() {
    val orderedSession = purchaseSession(status = PurchaseStatus.ORDERED)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardMutable(orderedSession)
    }

    assertEquals(
      "Purchase session ${orderedSession.sessionId} belongs to a ORDERED purchase and cannot be changed",
      refusal.message,
    )
  }

  @Test
  fun `a draft session can be changed`() {
    assertDoesNotThrow { purchaseSessionValidator.guardMutable(purchaseSession()) }
  }

  @Test
  fun `adding a product that already has a line is refused`() {
    val session = purchaseSession(lines = listOf(purchaseSessionLine(locationProductId = milkProductId)))

    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardNoDuplicateProductsAfterAdditions(
        session = session,
        additions = listOf(addMilk()),
        removals = emptyList(),
      )
    }

    assertEquals("A purchase cannot have more than one line for the same product.", refusal.message)
  }

  @Test
  fun `two additions of the same product are refused`() {
    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardNoDuplicateProductsAfterAdditions(
        session = purchaseSession(),
        additions = listOf(addMilk(), addMilk()),
        removals = emptyList(),
      )
    }

    assertEquals("A purchase cannot have more than one line for the same product.", refusal.message)
  }

  @Test
  fun `removing a line allows the same product to be added again in the same request`() {
    val existingLine = purchaseSessionLine(locationProductId = milkProductId)

    assertDoesNotThrow {
      purchaseSessionValidator.guardNoDuplicateProductsAfterAdditions(
        session = purchaseSession(lines = listOf(existingLine)),
        additions = listOf(addMilk()),
        removals = listOf(existingLine.identity),
      )
    }
  }

  @Test
  fun `adding a different product is allowed`() {
    val session = purchaseSession(lines = listOf(purchaseSessionLine(locationProductId = milkProductId)))

    assertDoesNotThrow {
      purchaseSessionValidator.guardNoDuplicateProductsAfterAdditions(
        session = session,
        additions = listOf(
          PurchaseSessionLineAddDto(
            locationProductId = breadProductId,
            userProvidedQuantityOrdered = quantityOf("1"),
            unitCost = Money.of(BigDecimal("2.00")),
          )
        ),
        removals = emptyList(),
      )
    }
  }

  @Test
  fun `updating a line that is not in the session is refused`() {
    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardUpdatesTargetExistingLines(
        updates = listOf(
          PurchaseSessionLineUpdateDto(
            identity = PurchaseSessionLineIdentity.mintFresh(),
            userProvidedQuantityOrdered = quantityOf("3"),
            unitId = UUID.randomUUID(),
            unitCost = Money.of(BigDecimal("10.00")),
          )
        ),
        linesByKey = emptyMap(),
      )
    }

    assertEquals("Attempted to update a line that is not in the purchase session", refusal.message)
  }

  @Test
  fun `two lines for the same product are refused after a change`() {
    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardNoDuplicateProducts(
        listOf(
          purchaseSessionLine(locationProductId = milkProductId),
          purchaseSessionLine(locationProductId = milkProductId),
        )
      )
    }

    assertEquals("A purchase cannot have more than one line for the same product.", refusal.message)
  }

  @Test
  fun `an order without lines is refused`() {
    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardHasLines(emptyList())
    }

    assertEquals("An order must have at least one item.", refusal.message)
  }

  @Test
  fun `an order with a zero unit cost is refused`() {
    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardPositiveUnitCosts(
        listOf(purchaseSessionLine(unitCost = "0.00"), purchaseSessionLine(unitCost = "10.00"))
      )
    }

    assertEquals("Line unit cost must be positive.", refusal.message)
  }

  @Test
  fun `an order with positive unit costs is allowed`() {
    assertDoesNotThrow {
      purchaseSessionValidator.guardPositiveUnitCosts(listOf(purchaseSessionLine(unitCost = "0.01")))
    }
  }

  private fun addMilk() = PurchaseSessionLineAddDto(
    locationProductId = milkProductId,
    userProvidedQuantityOrdered = quantityOf("1"),
    unitCost = Money.of(BigDecimal("10.00")),
  )

  private fun quantityOf(quantity: String) = PositiveUserProvidedQuantity.of(BigDecimal(quantity))
}
