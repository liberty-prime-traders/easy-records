package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDataFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftLineStateDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftStateDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityLog
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit.PurchaseSessionCommitter
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit.PurchaseSessionDraftSaver
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit.PurchaseSessionOrderPlacer
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseDraftSignature
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionSaveLifecycleTest {

  private val purchaseSessionStore = PurchaseSessionInMemoryStore()
  private val purchaseSessionLock = PurchaseSessionInMemoryLock()
  private var draftResponse = purchaseResponse()
  private var orderResponse = purchaseResponse(status = PurchaseStatus.ORDERED)
  private var persisterCalls = 0
  private val purchaseSessionPersister = mock(PurchaseSessionPersister::class.java) { invocation ->
    when (invocation.method.name) {
      "saveDraft" -> {
        persisterCalls++
        draftResponse
      }
      "placeOrder" -> {
        persisterCalls++
        orderResponse
      }
      else -> null
    }
  }
  private var inactiveProductIds: Set<UUID> = emptySet()
  private val locationProductService = mock(LocationProductService::class.java) { invocation ->
    when (invocation.method.name) {
      "guardAllActive" -> {
        val productIds = invocation.arguments.first() as Collection<*>
        if (productIds.any { it in inactiveProductIds }) {
          throw LibertyGenericException("Inactive products are not allowed")
        }
        null
      }
      else -> null
    }
  }
  private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java) { invocation ->
    when (invocation.method.name) {
      "findInactiveIds" -> inactiveProductIds
      else -> null
    }
  }
  private val userQualifier = mock(UserQualifier::class.java) { invocation ->
    when (invocation.method.name) {
      "getCreatorFullNames" -> invocation.getArgument<Set<UUID>>(0)
        .associateWith { "Test User" }
      else -> null
    }
  }
  private val purchaseSessionValidator = PurchaseSessionValidator(locationProductService)
  private val purchaseSessionAssembler = PurchaseSessionAssembler(
    locationProductDataFetcher,
    userQualifier,
  )
  private val purchaseActivityRecorder = mock(PurchaseActivityRecorder::class.java)
  private val purchaseSessionUpdateFinalizer = PurchaseSessionUpdateFinalizer(
    purchaseSessionStore,
    purchaseSessionAssembler,
    purchaseSessionValidator,
    purchaseActivityRecorder,
  )
  private var draftState: PurchaseDraftStateDto? = null
  private val purchaseDraftSnapshotFetcher = mock(PurchaseDraftSnapshotFetcher::class.java) { invocation ->
    when (invocation.method.name) {
      "getDraftState" -> draftState
      else -> null
    }
  }
  private val purchaseDraftDriftGuard = PurchaseDraftDriftGuard(purchaseDraftSnapshotFetcher)
  private val purchaseDataFetcher = mock(PurchaseDataFetcher::class.java)
  private val purchaseSessionCommitter = PurchaseSessionCommitter(
    purchaseSessionPersister,
    purchaseActivityRecorder,
    purchaseDataFetcher,
    purchaseDraftDriftGuard,
  )
  private val purchaseSessionDraftRecovery = PurchaseSessionDraftRecovery(
    mock(PurchaseActivityLog::class.java),
    mock(PurchaseSessionLoader::class.java),
  )
  private val draftSaver = PurchaseSessionDraftSaver(
    purchaseSessionStore,
    purchaseSessionCommitter,
    purchaseSessionValidator,
    purchaseSessionUpdateFinalizer,
    purchaseSessionLock,
    purchaseSessionDraftRecovery,
    purchaseActivityRecorder,
  )
  private val orderPlacer = PurchaseSessionOrderPlacer(
    purchaseSessionStore,
    purchaseSessionCommitter,
    purchaseSessionValidator,
    purchaseSessionAssembler,
    purchaseSessionLock,
    purchaseSessionDraftRecovery,
    purchaseActivityRecorder,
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
    assertNotNull(storedSession.purchaseSignature)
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
  fun `an order is still placed when the store delete fails and the refusal tells the user to refresh`() {
    val purchaseId = UUID.randomUUID()
    val savedLine = purchaseSessionLine(identity = PurchaseSessionLineIdentity.persisted(UUID.randomUUID()))
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      purchaseId = purchaseId,
      referenceNumber = "PO-0002",
      lines = listOf(savedLine),
    )
    val failingStore = mock(PurchaseSessionStore::class.java)
    `when`(failingStore.load(session.sessionId)).thenReturn(session)
    doThrow(IllegalStateException("redis unavailable")).`when`(failingStore).delete(session.sessionId)
    val failingOrderPlacer = PurchaseSessionOrderPlacer(
      failingStore,
      purchaseSessionCommitter,
      purchaseSessionValidator,
      purchaseSessionAssembler,
      purchaseSessionLock,
      purchaseSessionDraftRecovery,
      purchaseActivityRecorder,
    )

    val refusal = assertThrows(PurchaseFailure::class.java) {
      failingOrderPlacer.placeOrder(session.sessionId)
    }

    assertEquals(PurchaseFailureCode.Session.STORE_NOT_UPDATED, refusal.code)
    assertEquals(
      "The purchase was ordered, but it could not be removed from your unsaved purchases. " +
        "Refresh the Purchases list.",
      refusal.message,
    )
    assertEquals(1, persisterCalls)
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

    assertEquals("Add at least one product before placing the order.", refusal.message)
    assertEquals(0, persisterCalls)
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
    assertEquals(0, persisterCalls)
  }

  @Test
  fun `saving a draft with an inactive product is refused before the purchase service is called`() {
    val inactiveProductId = UUID.randomUUID()
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      lines = listOf(purchaseSessionLine(locationProductId = inactiveProductId)),
    )
    purchaseSessionStore.save(session)
    inactiveProductIds = setOf(inactiveProductId)
    val original = purchaseSessionStore.load(session.sessionId)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      draftSaver.saveDraft(session.sessionId)
    }

    assertEquals(PurchaseSessionValidator.PRODUCT_UNAVAILABLE_MESSAGE, refusal.message)
    assertEquals(0, persisterCalls)
    assertEquals(original, purchaseSessionStore.load(session.sessionId))
  }

  @Test
  fun `placing an order with an inactive product is refused before the purchase service is called`() {
    val inactiveProductId = UUID.randomUUID()
    val savedLine = purchaseSessionLine(
      identity = PurchaseSessionLineIdentity.persisted(UUID.randomUUID()),
      locationProductId = inactiveProductId,
    )
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      purchaseId = UUID.randomUUID(),
      lines = listOf(savedLine),
    )
    purchaseSessionStore.save(session)
    inactiveProductIds = setOf(inactiveProductId)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      orderPlacer.placeOrder(session.sessionId)
    }

    assertEquals(PurchaseSessionValidator.PRODUCT_UNAVAILABLE_MESSAGE, refusal.message)
    assertEquals(0, persisterCalls)
    assertNotNull(purchaseSessionStore.loadOrNull(session.sessionId))
  }

  @Test
  fun `saving a linked session whose draft changed outside it is refused before the purchase service is called`() {
    val purchaseId = UUID.randomUUID()
    val line = purchaseSessionLine(identity = PurchaseSessionLineIdentity.persisted(UUID.randomUUID()))
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      purchaseId = purchaseId,
      lines = listOf(line),
    )
    val signedSession = session.copy(purchaseSignature = PurchaseDraftSignature.of(session))
    purchaseSessionStore.save(signedSession)
    draftState = PurchaseDraftStateDto(
      supplierId = signedSession.header.supplierId,
      purchaseStatus = PurchaseStatus.DRAFT,
      notes = "Someone else changed this",
      dateOrdered = signedSession.header.dateOrdered,
      orderedById = signedSession.header.orderedById,
      lines = listOf(
        PurchaseDraftLineStateDto(
          id = line.identity.id!!,
          locationProductId = line.locationProductId,
          userProvidedQuantityOrdered = line.userProvidedQuantityOrdered,
          unitId = line.unitId,
          unitCost = line.unitCost,
        )
      ),
    )

    val refusal = assertThrows(LibertyGenericException::class.java) {
      draftSaver.saveDraft(session.sessionId)
    }

    assertEquals(
      "This purchase was changed elsewhere. Refresh the page and reopen it from the Purchases list.",
      refusal.message,
    )
    assertEquals(0, persisterCalls)
    assertNotNull(purchaseSessionStore.loadOrNull(session.sessionId))
  }

  @Test
  fun `the response marks inactive lines and warns when another user touched the session recently`() {
    val inactiveProductId = UUID.randomUUID()
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      lines = listOf(
        purchaseSessionLine(locationProductId = inactiveProductId),
        purchaseSessionLine(locationProductId = UUID.randomUUID()),
      ),
    ).markVisited(UUID.randomUUID())
    purchaseSessionStore.save(session)
    inactiveProductIds = setOf(inactiveProductId)

    val response = purchaseSessionAssembler.buildResponse(session)

    assertEquals(listOf(false, true), response.lines.map { it.productActive })
    assertTrue(response.uiOptions.showActiveUserWarning)
    assertEquals("Test User", response.createdBy)
    assertEquals("Test User", response.lastAccessedBy)
  }
}
