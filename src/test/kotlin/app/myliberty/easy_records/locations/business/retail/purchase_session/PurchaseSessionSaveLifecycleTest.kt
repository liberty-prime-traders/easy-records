package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit.PurchaseSessionDraftSaver
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit.PurchaseSessionOrderPlacer
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionSaveLifecycleTest {

  private val purchaseSessionStore = PurchaseSessionInMemoryStore()
  private val purchaseSessionLock = PurchaseSessionInMemoryLock()
  private var draftResponse = purchaseResponse()
  private var orderResponse = purchaseResponse(status = PurchaseStatus.ORDERED)
  private val purchaseSessionPersister = mock(PurchaseSessionPersister::class.java) { invocation ->
    when (invocation.method.name) {
      "saveDraft" -> draftResponse
      "placeOrder" -> orderResponse
      else -> null
    }
  }
  private val purchaseSessionValidator = PurchaseSessionValidator()
  private val purchaseSessionAssembler = PurchaseSessionAssembler()
  private val purchaseSessionUpdateFinalizer = PurchaseSessionUpdateFinalizer(
    purchaseSessionStore,
    purchaseSessionAssembler,
  )
  private val draftSaver = PurchaseSessionDraftSaver(
    purchaseSessionStore,
    purchaseSessionPersister,
    purchaseSessionValidator,
    purchaseSessionUpdateFinalizer,
    purchaseSessionLock,
  )
  private val orderPlacer = PurchaseSessionOrderPlacer(
    purchaseSessionStore,
    purchaseSessionPersister,
    purchaseSessionValidator,
    purchaseSessionAssembler,
    purchaseSessionLock,
  )

  @Test
  fun `saving a new session as a draft links it to the created purchase and keeps it open`() {
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      lines = listOf(purchaseSessionLine()),
    )
    purchaseSessionStore.save(session)
    val purchaseId = UUID.randomUUID()
    draftResponse = purchaseResponse(
      id = purchaseId,
      referenceNumber = "PO-0001",
      status = PurchaseStatus.DRAFT,
      lines = listOf(purchaseLineResponse(storageUnitsPerUserProvidedUnit = 12)),
    )

    val response = draftSaver.saveDraft(session.sessionId)

    assertEquals(purchaseId, response.purchaseId)
    assertEquals("PO-0001", response.referenceNumber)
    assertEquals(PurchaseStatus.DRAFT, response.purchaseStatus)
    val storedSession = purchaseSessionStore.load(session.sessionId)
    assertEquals(purchaseId, storedSession.purchaseId)
    assertEquals("PO-0001", storedSession.referenceNumber)
    assertTrue(storedSession.lines.single().identity.isPersisted())
    assertEquals(storedSession, purchaseSessionStore.findOpenSessionForPurchase(purchaseId))
  }

  @Test
  fun `placing an order removes the session from the store and returns the order status`() {
    val purchaseId = UUID.randomUUID()
    val savedLine = purchaseSessionLine(identity = PurchaseSessionLineIdentity.persisted(UUID.randomUUID()))
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      purchaseId = purchaseId,
      referenceNumber = "PO-0002",
      lines = listOf(savedLine),
    )
    purchaseSessionStore.save(session)
    orderResponse = purchaseResponse(
      id = purchaseId,
      referenceNumber = "PO-0002",
      status = PurchaseStatus.ORDERED,
      lines = listOf(purchaseLineResponse()),
    )

    val response = orderPlacer.placeOrder(session.sessionId)

    assertEquals(PurchaseStatus.ORDERED, response.purchaseStatus)
    assertEquals("PO-0002", response.referenceNumber)
    assertNull(purchaseSessionStore.loadOrNull(session.sessionId))
    assertNull(purchaseSessionStore.findOpenSessionForPurchase(purchaseId))
  }

  @Test
  fun `an order with no lines is refused before the purchase service is called`() {
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      lines = emptyList(),
    )
    purchaseSessionStore.save(session)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      orderPlacer.placeOrder(session.sessionId)
    }

    assertEquals("An order must have at least one item.", refusal.message)
    assertNotNull(purchaseSessionStore.loadOrNull(session.sessionId))
  }

  @Test
  fun `a session whose purchase is no longer a draft cannot be saved or ordered`() {
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      status = PurchaseStatus.ORDERED,
    )
    purchaseSessionStore.save(session)

    assertThrows(LibertyGenericException::class.java) { draftSaver.saveDraft(session.sessionId) }
    assertThrows(LibertyGenericException::class.java) { orderPlacer.placeOrder(session.sessionId) }
  }
}
