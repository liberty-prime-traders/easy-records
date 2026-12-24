package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseCreateDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseService
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class PurchaseSessionPersisterTest {

  private var purchaseServiceResponse: PurchaseResponseDto = purchaseResponse()
  private var calledMethod: String? = null
  private var capturedCreateDto: PurchaseCreateDto? = null
  private var capturedUpdateDto: PurchaseUpdateDto? = null

  // Matchers such as any() return null, which Kotlin rejects for the non-null purchase DTOs.
  private val purchaseService = mock(PurchaseService::class.java) { invocation ->
    val dto = invocation.arguments.firstOrNull()
    when (invocation.method.name) {
      "createDraft", "createOrder" -> {
        calledMethod = invocation.method.name
        capturedCreateDto = dto as PurchaseCreateDto
        purchaseServiceResponse
      }
      "updateDraft", "convertDraftToOrder" -> {
        calledMethod = invocation.method.name
        capturedUpdateDto = dto as PurchaseUpdateDto
        purchaseServiceResponse
      }
      else -> null
    }
  }
  private val persister = PurchaseSessionPersister(purchaseService)

  private val transientMilk = purchaseSessionLine(
    identity = PurchaseSessionLineIdentity.mintFreshIdentity(),
    quantityOrdered = "3",
    unitCost = "10.00",
  )
  private val savedBread = purchaseSessionLine(
    identity = PurchaseSessionLineIdentity.persisted(UUID.randomUUID()),
    quantityOrdered = "2",
    unitCost = "4.50",
  )

  @Test
  fun `a new session is created as a draft with its lines and header`() {
    val session = purchaseSession(
      header = purchaseSessionHeader(
        notes = "Ring the bell",
        dateOrdered = OffsetDateTime.parse("2026-12-12T08:00:00Z"),
        orderedById = UUID.randomUUID(),
      ),
      lines = listOf(transientMilk),
    )

    persister.saveDraft(session)

    assertEquals("createDraft", calledMethod)
    val createDto = capturedCreateDto!!
    assertEquals(testSupplierId, createDto.supplierId)
    assertEquals("Ring the bell", createDto.notes)
    assertEquals(OffsetDateTime.parse("2026-12-12T08:00:00Z"), createDto.dateOrdered)
    assertEquals(session.header.orderedById, createDto.orderedById)
    assertEquals(1, createDto.linesToAdd.size)
    val line = createDto.linesToAdd.single()
    assertEquals(transientMilk.locationProductId, line.locationProductId)
    assertEquals(PositiveUserProvidedQuantity.of(BigDecimal("3")), line.userProvidedQuantityOrdered)
    assertEquals(transientMilk.unitId, line.unitId)
    assertEquals(Money.of(BigDecimal("10.00")), line.unitCost)
  }

  @Test
  fun `a saved session updates the draft with additions, edits, and removals`() {
    val removedLineId = UUID.randomUUID()
    val session = purchaseSession(
      purchaseId = UUID.randomUUID(),
      lines = listOf(savedBread, transientMilk),
      removedLineIds = setOf(removedLineId),
    )

    persister.saveDraft(session)

    assertEquals("updateDraft", calledMethod)
    val updateDto = capturedUpdateDto!!
    assertEquals(session.purchaseId, updateDto.id)
    assertEquals(testSupplierId, updateDto.supplierId)
    assertEquals(session.header.notes, updateDto.notes?.orElse(null))
    assertFalse(updateDto.dateOrdered!!.isPresent)
    assertFalse(updateDto.orderedById!!.isPresent)
    assertEquals(setOf(removedLineId), updateDto.linesToRemove)
    assertEquals(1, updateDto.linesToAdd.size)
    assertEquals(transientMilk.locationProductId, updateDto.linesToAdd.single().locationProductId)
    assertEquals(1, updateDto.linesToUpdate.size)
    val editedLine = updateDto.linesToUpdate.single()
    assertEquals(savedBread.identity.id, editedLine.id)
    assertEquals(PositiveUserProvidedQuantity.of(BigDecimal("2")), editedLine.userProvidedQuantityOrdered)
  }

  @Test
  fun `a new session is placed as a new order, not as a draft`() {
    val session = purchaseSession(lines = listOf(transientMilk))

    persister.placeOrder(session)

    assertEquals("createOrder", calledMethod)
    assertTrue(capturedCreateDto!!.linesToAdd.isNotEmpty())
  }

  @Test
  fun `a saved session is converted from its draft to an order`() {
    val session = purchaseSession(purchaseId = UUID.randomUUID(), lines = listOf(savedBread))

    persister.placeOrder(session)

    assertEquals("convertDraftToOrder", calledMethod)
    assertEquals(session.purchaseId, capturedUpdateDto!!.id)
    assertEquals(1, capturedUpdateDto!!.linesToUpdate.size)
  }

  @Test
  fun `a session with a saved line but no purchase is refused rather than creating a duplicate`() {
    val session = purchaseSession(lines = listOf(savedBread))

    val refusal = assertThrows(LibertyGenericException::class.java) {
      persister.saveDraft(session)
    }

    assertTrue(refusal.message.contains("has a saved line but no purchase"))
  }
}
