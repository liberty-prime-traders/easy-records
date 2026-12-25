package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionStartDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler.PurchaseSessionHandler
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionHandlerTest {

  private val store = PurchaseSessionInMemoryStore()
  private val lock = PurchaseSessionInMemoryLock()
  private val loader = mock(PurchaseSessionLoader::class.java)
  private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java) { invocation ->
    when (invocation.method.name) {
      "findInactiveIds" -> emptySet<UUID>()
      else -> null
    }
  }
  private val userQualifier = mock(UserQualifier::class.java) { invocation ->
    when (invocation.method.name) {
      "getCreatorFullNames" -> invocation.getArgument<Set<UUID>>(0)
        .associateWith { userId -> "User $userId" }
      else -> null
    }
  }
  private val assembler = PurchaseSessionAssembler(locationProductDataFetcher, userQualifier)
  private val validator = PurchaseSessionValidator(mock(LocationProductService::class.java))
  private val activityRecorder = mock(PurchaseActivityRecorder::class.java)
  private val finalizer = PurchaseSessionUpdateFinalizer(store, assembler, validator, activityRecorder)
  private val copier = PurchaseSessionCopier(mock(PurchaseDraftSnapshotFetcher::class.java))
  private val handler =
    PurchaseSessionHandler(store, loader, copier, assembler, finalizer, validator, lock, activityRecorder)

  @Test
  fun `abandoning a session that is already gone is a no-op`() {
    assertDoesNotThrow { handler.abandon(UUID.randomUUID()) }
  }

  @Test
  fun `abandoning removes the session`() {
    val session = purchaseSession(locationId = SessionContextProvider.getLocationId())
    store.save(session)

    handler.abandon(session.sessionId)

    assertNull(store.loadOrNull(session.sessionId))
  }

  @Test
  fun `abandoning when the store cannot delete is refused as store not updated`() {
    val session = purchaseSession(locationId = SessionContextProvider.getLocationId())
    val failingStore = mock(PurchaseSessionStore::class.java)
    `when`(failingStore.loadOrNull(session.sessionId)).thenReturn(session)
    doThrow(IllegalStateException("redis unavailable")).`when`(failingStore).delete(session.sessionId)
    val failingHandler =
      PurchaseSessionHandler(failingStore, loader, copier, assembler, finalizer, validator, lock, activityRecorder)

    val refusal = assertThrows(PurchaseFailure::class.java) {
      failingHandler.abandon(session.sessionId)
    }

    assertEquals(PurchaseFailureCode.Session.STORE_NOT_UPDATED, refusal.code)
    assertEquals("The unsaved purchase could not be discarded. Try again.", refusal.message)
    verifyNoInteractions(activityRecorder)
  }

  @Test
  fun `abandoning another location's session is refused and keeps it`() {
    val session = purchaseSession(locationId = UUID.randomUUID())
    store.save(session)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      handler.abandon(session.sessionId)
    }

    assertEquals(
      "This unsaved purchase belongs to another location. Open Purchases for that location.",
      refusal.message,
    )
    assertNotNull(store.loadOrNull(session.sessionId))
  }

  @Test
  fun `starting an existing session returns it passively with the active user warning`() {
    val otherUserId = UUID.randomUUID()
    val orderedById = UUID.randomUUID()
    val purchaseId = UUID.randomUUID()
    val line = purchaseSessionLine(identity = PurchaseSessionLineIdentity.persisted(UUID.randomUUID()))
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      purchaseId = purchaseId,
      referenceNumber = "PO-0042",
      header = purchaseSessionHeader(orderedById = orderedById, orderedByName = "Buyer"),
      lines = listOf(line),
    ).copy(
      lastAccessedById = otherUserId,
      lastAccessedAt = DateTimes.Offset.Now.organization(),
    )
    store.save(session)

    val response = handler.start(PurchaseSessionStartDto(purchaseId = purchaseId))

    assertEquals(session.sessionId, response.id)
    assertEquals("User ${session.createdById}", response.createdBy)
    assertEquals("User $otherUserId", response.lastAccessedBy)
    assertEquals(session.header.supplierId, response.header.supplierId)
    assertEquals(session.header.supplierName, response.header.supplierName)
    assertEquals(session.header.notes, response.header.notes)
    assertEquals(orderedById, response.header.orderedById)
    assertEquals("Buyer", response.header.orderedBy)
    assertEquals(line.identity, response.lines.single().identity)
    assertTrue(response.uiOptions.showActiveUserWarning)
    val storedSession = store.load(session.sessionId)
    assertEquals(otherUserId, storedSession.lastAccessedById)
    verifyNoInteractions(loader)
  }

  @Test
  fun `acquiring a session marks the caller as the last user and clears the warning`() {
    val otherUserId = UUID.randomUUID()
    val currentUserId = SessionContextProvider.getUserId()
    val session = purchaseSession(locationId = SessionContextProvider.getLocationId()).copy(
      lastAccessedById = otherUserId,
      lastAccessedAt = DateTimes.Offset.Now.organization(),
    )
    store.save(session)

    val response = handler.acquireSession(session.sessionId)

    assertEquals(session.sessionId, response.id)
    assertEquals("User $currentUserId", response.lastAccessedBy)
    assertFalse(response.uiOptions.showActiveUserWarning)
    assertEquals(currentUserId, store.load(session.sessionId).lastAccessedById)
  }

  @Test
  fun `listing unsaved purchases returns passive summaries for this location`() {
    val currentUserId = SessionContextProvider.getUserId()
    val locationId = SessionContextProvider.getLocationId()
    val mine = purchaseSession(
      locationId = locationId,
      lines = listOf(purchaseSessionLine()),
    ).copy(createdById = currentUserId)
    val anotherUsers = purchaseSession(locationId = locationId)
    val linkedPurchase = purchaseSession(locationId = locationId, purchaseId = UUID.randomUUID())
    val anotherLocation = purchaseSession(locationId = UUID.randomUUID())
    listOf(mine, anotherUsers, linkedPurchase, anotherLocation).forEach(store::save)

    val mySummaries = handler.getSessionsForUnsavedPurchases(mineOnly = true)
    val allSummaries = handler.getSessionsForUnsavedPurchases(mineOnly = false)

    assertEquals(listOf(mine.sessionId), mySummaries.map { it.id })
    val summary = mySummaries.single()
    assertEquals("User ${mine.createdById}", summary.createdBy)
    assertEquals("User ${mine.lastAccessedById}", summary.lastAccessedBy)
    assertEquals(testSupplierId, summary.supplierId)
    assertEquals("Acme Supplies", summary.supplierName)
    assertEquals(1, summary.lineCount)
    assertEquals(mine.orderedTotal(), summary.orderedTotal)
    assertEquals(setOf(mine.sessionId, anotherUsers.sessionId), allSummaries.map { it.id }.toSet())
    assertEquals(mine, store.load(mine.sessionId))
    verifyNoInteractions(loader, activityRecorder)
  }
}
