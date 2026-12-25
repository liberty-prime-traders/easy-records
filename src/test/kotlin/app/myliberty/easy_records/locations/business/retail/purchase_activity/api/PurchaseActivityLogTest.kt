package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import app.myliberty.easy_records.locations.business.retail.purchase_activity.PurchaseActivityEntity
import app.myliberty.easy_records.locations.business.retail.purchase_activity.PurchaseActivityRepository
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.springframework.data.domain.Pageable
import java.time.OffsetDateTime
import java.util.UUID

class PurchaseActivityLogTest {

  private var repositoryRows: List<PurchaseActivityEntity> = emptyList()
  private var lastPageable: Pageable? = null
  private var draftPurchaseIds: List<UUID> = emptyList()
  private var orderedPurchaseIds: List<UUID> = emptyList()
  private val purchaseActivityRepository = mock(PurchaseActivityRepository::class.java) { invocation ->
    when (invocation.method.name) {
      "findActivityFor" -> {
        lastPageable = invocation.getArgument(2)
        repositoryRows
      }
      "findSavedPurchaseIds" -> {
        val action = invocation.getArgument<PurchaseActivityAction>(1)
        when (action) {
          PurchaseActivityAction.DRAFT_SAVED -> draftPurchaseIds
          PurchaseActivityAction.PURCHASE_ORDERED -> orderedPurchaseIds
          else -> emptyList()
        }
      }
      else -> null
    }
  }
  private val creatorNamesById = mutableMapOf<UUID, String>()
  private val userQualifier = mock(UserQualifier::class.java) { invocation ->
    when (invocation.method.name) {
      "getCreatorFullNames" -> invocation.getArgument<Set<UUID>>(0)
        .associateWith { creatorId -> creatorNamesById.getValue(creatorId) }
      else -> null
    }
  }
  private val purchaseActivityLog = PurchaseActivityLog(purchaseActivityRepository, userQualifier)

  @Test
  fun `entriesFor maps activity rows newest-first with one batched creator lookup`() {
    val sessionId = UUID.randomUUID()
    val purchaseId = UUID.randomUUID()
    val creatorId = UUID.randomUUID()
    val activityId = UUID.randomUUID()
    val createdOn = OffsetDateTime.parse("2030-03-10T10:00:00Z")
    val row = PurchaseActivityEntity(
      purchaseId = purchaseId,
      sessionId = sessionId,
      sessionRef = 4L,
      action = PurchaseActivityAction.LINE_ADDED,
      outcome = PurchaseActivityOutcome.SUCCEEDED,
      failureCode = null,
      failureMessage = null,
      details = mapOf("count" to 2),
    ).apply {
      id = activityId
      createdById = creatorId
      this.createdOn = createdOn
    }
    repositoryRows = listOf(row)
    creatorNamesById[creatorId] = "Amina"

    val entries = purchaseActivityLog.entriesFor(sessionId, purchaseId)

    assertEquals(
      listOf(
        PurchaseActivityEntry(
          id = activityId,
          action = PurchaseActivityAction.LINE_ADDED,
          outcome = PurchaseActivityOutcome.SUCCEEDED,
          failureCode = null,
          failureMessage = null,
          details = mapOf("count" to 2),
          createdOn = createdOn,
          createdById = creatorId,
          createdByName = "Amina",
        )
      ),
      entries,
    )
    assertEquals(PurchaseActivityLog.DEFAULT_LIMIT, lastPageable?.pageSize)
    assertEquals(0, lastPageable?.pageNumber)
  }

  @Test
  fun `entriesFor limits the request to the maximum page size`() {
    purchaseActivityLog.entriesFor(UUID.randomUUID(), null, limit = 10_000)

    assertEquals(PurchaseActivityLog.MAXIMUM_LIMIT, lastPageable?.pageSize)
  }

  @Test
  fun `entriesFor clamps a limit below one to a single entry`() {
    purchaseActivityLog.entriesFor(UUID.randomUUID(), null, limit = 0)

    assertEquals(1, lastPageable?.pageSize)
  }

  @Test
  fun `entriesFor loads every creator name in one batch lookup`() {
    val firstCreator = UUID.randomUUID()
    val secondCreator = UUID.randomUUID()
    repositoryRows = listOf(activityRow(firstCreator), activityRow(secondCreator))
    creatorNamesById[firstCreator] = "Amina"
    creatorNamesById[secondCreator] = "Beto"

    val entries = purchaseActivityLog.entriesFor(UUID.randomUUID(), null, limit = 50)

    assertEquals(listOf("Amina", "Beto"), entries.map { it.createdByName })
    verify(userQualifier).getCreatorFullNames(setOf(firstCreator, secondCreator))
  }

  @Test
  fun `recovery lookups return the saved purchase id for the session`() {
    val sessionId = UUID.randomUUID()
    val draftPurchaseId = UUID.randomUUID()
    val orderedPurchaseId = UUID.randomUUID()

    draftPurchaseIds = listOf(draftPurchaseId)
    orderedPurchaseIds = emptyList()
    assertEquals(draftPurchaseId, purchaseActivityLog.draftPurchaseIdOfSession(sessionId))
    assertNull(purchaseActivityLog.orderedPurchaseIdOfSession(sessionId))

    draftPurchaseIds = emptyList()
    orderedPurchaseIds = listOf(orderedPurchaseId)
    assertEquals(orderedPurchaseId, purchaseActivityLog.orderedPurchaseIdOfSession(sessionId))
  }

  @Test
  fun `a session matching more than one saved purchase is refused as ambiguous`() {
    draftPurchaseIds = listOf(UUID.randomUUID(), UUID.randomUUID())

    val refusal = assertThrows(PurchaseFailure::class.java) {
      purchaseActivityLog.draftPurchaseIdOfSession(UUID.randomUUID())
    }

    assertEquals(PurchaseFailureCode.Purchase.AMBIGUOUS_RECOVERY, refusal.code)
    assertEquals(
      "This unsaved purchase matches more than one saved purchase. " +
        "Refresh the Purchases list and open it from there.",
      refusal.message,
    )
  }

  private fun activityRow(creatorId: UUID): PurchaseActivityEntity =
    PurchaseActivityEntity(
      purchaseId = null,
      sessionId = UUID.randomUUID(),
      sessionRef = 1L,
      action = PurchaseActivityAction.LINE_ADDED,
      outcome = PurchaseActivityOutcome.SUCCEEDED,
      failureCode = null,
      failureMessage = null,
      details = null,
    ).apply {
      id = UUID.randomUUID()
      createdById = creatorId
      createdOn = OffsetDateTime.parse("2030-03-10T10:00:00Z")
    }
}
