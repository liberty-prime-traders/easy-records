package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions

@WithDefaultLocationSession
class PurchaseSessionUpdateFinalizerTest {

  private val store = PurchaseSessionInMemoryStore()
  private val assembler = mock(PurchaseSessionAssembler::class.java)
  private val validator = PurchaseSessionValidator(mock(LocationProductService::class.java))
  private val finalizer = PurchaseSessionUpdateFinalizer(
    store,
    assembler,
    validator,
    mock(PurchaseActivityRecorder::class.java),
  )

  @Test
  fun `a mutation that breaks structural validation is refused before the session is stored`() {
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      lines = listOf(purchaseSessionLine(unitCost = "10.00")),
    )
    store.save(session)
    val oversizedSession = session.copy(
      lines = listOf(
        purchaseSessionLine(
          identity = session.lines.single().identity,
          locationProductId = session.lines.single().locationProductId,
          quantityOrdered = "2000000000",
          unitCost = "999999999999.99",
        )
      )
    )

    val refusal = assertThrows(LibertyGenericException::class.java) {
      finalizer.finalize(oversizedSession)
    }

    assertEquals(
      "Line total of P-1 - Drinks - Milk must not exceed 999999999999.99",
      refusal.message,
    )
    assertEquals(session, store.load(session.sessionId))
    verifyNoInteractions(assembler)
  }
}
