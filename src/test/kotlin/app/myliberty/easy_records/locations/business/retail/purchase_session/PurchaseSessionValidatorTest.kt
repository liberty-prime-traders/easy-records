package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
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
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import java.math.BigDecimal
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionValidatorTest {

  private val locationProductService = mock(LocationProductService::class.java)
  private val purchaseSessionValidator = PurchaseSessionValidator(locationProductService)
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

  @Test
  fun `structural validation accepts a normal session`() {
    assertDoesNotThrow {
      purchaseSessionValidator.validate(
        purchaseSession(lines = listOf(purchaseSessionLine(quantityOrdered = "2", unitCost = "10.00")))
      )
    }
  }

  @Test
  fun `structural validation refuses a line total above the maximum`() {
    val session = purchaseSession(
      lines = listOf(
        purchaseSessionLine(
          productLabel = "P-1 - Drinks - Milk",
          quantityOrdered = "2000000000",
          unitCost = "999999999999.99",
        )
      )
    )

    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.validate(session)
    }

    assertEquals(
      "Line total of P-1 - Drinks - Milk must not exceed 999999999999.99",
      refusal.message,
    )
  }

  @Test
  fun `structural validation refuses a purchase total above the maximum`() {
    val session = purchaseSession(
      lines = listOf(
        purchaseSessionLine(
          locationProductId = milkProductId,
          quantityOrdered = "1",
          unitCost = "600000000000.00",
        ),
        purchaseSessionLine(
          locationProductId = breadProductId,
          quantityOrdered = "1",
          unitCost = "600000000000.00",
        ),
      )
    )

    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.validate(session)
    }

    assertEquals("Purchase total must not exceed 999999999999.99", refusal.message)
  }

  @Test
  fun `saving refuses a session with an inactive product`() {
    val inactiveLine = purchaseSessionLine(locationProductId = milkProductId)
    val session = purchaseSession(lines = listOf(inactiveLine))
    doThrow(LibertyGenericException("Inactive products are not allowed"))
      .`when`(locationProductService).guardAllActive(listOf(milkProductId))

    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.validatedForSave(session)
    }

    assertEquals("Inactive products are not allowed", refusal.message)
  }

  @Test
  fun `saving checks all line products are active`() {
    val session = purchaseSession(
      lines = listOf(
        purchaseSessionLine(locationProductId = milkProductId),
        purchaseSessionLine(locationProductId = breadProductId),
      )
    )

    purchaseSessionValidator.validatedForSave(session)

    verify(locationProductService).guardAllActive(listOf(milkProductId, breadProductId))
  }

  private fun addMilk() = PurchaseSessionLineAddDto(
    locationProductId = milkProductId,
    userProvidedQuantityOrdered = quantityOf("1"),
    unitCost = Money.of(BigDecimal("10.00")),
  )

  private fun quantityOf(quantity: String) = PositiveUserProvidedQuantity.of(BigDecimal(quantity))
}
