package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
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
      "This unsaved purchase belongs to another location. Open Purchases for that location.",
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
      "This purchase can no longer be changed. Copy it from the Purchases list to start a new one.",
      refusal.message,
    )
  }

  @Test
  fun `a draft session can be changed`() {
    assertDoesNotThrow { purchaseSessionValidator.guardMutable(purchaseSession()) }
  }

  @Test
  fun `one line per product is allowed`() {
    assertDoesNotThrow {
      purchaseSessionValidator.guardNoDuplicateProducts(
        listOf(
          purchaseSessionLine(locationProductId = milkProductId),
          purchaseSessionLine(locationProductId = breadProductId),
        )
      )
    }
  }

  @Test
  fun `updating a line that is not in the session is refused`() {
    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardUpdatesTargetExistingLines(
        updates = listOf(
          PurchaseSessionLineUpdateDto(
            identity = PurchaseSessionLineIdentity.mintFreshIdentity(),
            userProvidedQuantityOrdered = quantityOf("3"),
            unitId = UUID.randomUUID(),
            unitCost = Money.of(BigDecimal("10.00")),
          )
        ),
        linesByKey = emptyMap(),
      )
    }

    assertEquals(
      "A line changed before the purchase was updated. Refresh the page and try again.",
      refusal.message,
    )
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

    assertEquals("A purchase can have only one line for each product.", refusal.message)
  }

  @Test
  fun `an order without lines is refused`() {
    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardHasLines(emptyList())
    }

    assertEquals("Add at least one product before placing the order.", refusal.message)
  }

  @Test
  fun `an order with a zero unit cost is refused`() {
    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionValidator.guardPositiveUnitCosts(
        listOf(purchaseSessionLine(unitCost = "0.00"), purchaseSessionLine(unitCost = "10.00"))
      )
    }

    assertEquals(
      "Enter a cost greater than zero for every line before placing the order.",
      refusal.message,
    )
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

    assertEquals(PurchaseSessionValidator.PRODUCT_UNAVAILABLE_MESSAGE, refusal.message)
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

  private fun quantityOf(quantity: String) = PositiveUserProvidedQuantity.of(BigDecimal(quantity))
}
