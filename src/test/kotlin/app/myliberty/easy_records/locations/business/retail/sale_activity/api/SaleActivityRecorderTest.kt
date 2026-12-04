package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityEntity
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.UUID

class SaleActivityRecorderTest {

    private val savedRows = mutableListOf<SaleActivityEntity>()
    private var saveAllCalls = 0
    private val saleActivityRepository = mock(SaleActivityRepository::class.java) { invocation ->
        when (invocation.method.name) {
            "saveAll" -> {
                val rows = invocation.getArgument<Iterable<SaleActivityEntity>>(0).toList()
                savedRows += rows
                saveAllCalls += 1
                rows
            }
            else -> null
        }
    }
    private val saleActivityRecorder = SaleActivityRecorder(saleActivityRepository)

    @Test
    fun `rows recorded together are inserted in one batch`() {
        val rows = (1..3).map {
            SucceededSaleActivity(activityContext(saleIds = setOf(UUID.randomUUID())), SaleActivityAction.LINE_REMOVED)
        }

        saleActivityRecorder.recordSucceededAll(rows)

        assertEquals(1, saveAllCalls)
        assertEquals(3, savedRows.size)
    }

    @Test
    fun `a change made outside any session gets a session of its own`() {
        val saleId = UUID.randomUUID()
        `when`(saleActivityRepository.nextSessionRef()).thenReturn(11L)

        saleActivityRecorder.recordOutsideSession(
            saleId,
            SaleActivityAction.NOTES_CHANGED,
            mapOf(SaleActivityDetail.CHANGED to true),
        )

        val row = savedRows.single()
        assertEquals(saleId, row.saleId)
        assertEquals(11L, row.sessionRef)
        assertEquals(SaleActivityAction.NOTES_CHANGED, row.action)
        assertEquals(mapOf("changed" to true), row.details)
    }

    @Test
    fun `a failure with no session yet gets a session of its own with one row per involved sale`() {
        val firstSaleId = UUID.randomUUID()
        val secondSaleId = UUID.randomUUID()
        `when`(saleActivityRepository.nextSessionRef()).thenReturn(12L)

        saleActivityRecorder.recordFailedInNewSession(
            SaleActivityAction.CONSOLIDATION_STARTED,
            SaleFailureCode.Consolidation.SALE_NOT_CONSOLIDATABLE,
            "Sale cannot be consolidated",
            setOf(firstSaleId, secondSaleId),
        )

        assertEquals(setOf(firstSaleId, secondSaleId), savedRows.map { it.saleId }.toSet())
        assertEquals(setOf(12L), savedRows.map { it.sessionRef }.toSet())
        assertEquals(1, savedRows.map { it.sessionId }.distinct().size)
        assertEquals(SaleActivityOutcome.FAILED, savedRows.first().outcome)
    }

    @Test
    fun `a succeeded change writes one row for each sale it touches`() {
        val firstSaleId = UUID.randomUUID()
        val secondSaleId = UUID.randomUUID()

        saleActivityRecorder.recordSucceeded(
            activityContext(saleIds = setOf(firstSaleId, secondSaleId)),
            SaleActivityAction.LINE_QUANTITY_CHANGED,
        )

        assertEquals(setOf(firstSaleId, secondSaleId), savedRows.map { it.saleId }.toSet())
        assertEquals(2, savedRows.size)
        assertEquals(SaleActivityOutcome.SUCCEEDED, savedRows.first().outcome)
    }

    @Test
    fun `a succeeded change before the sale is saved writes one row with no sale id`() {
        saleActivityRecorder.recordSucceeded(activityContext(), SaleActivityAction.SALE_OPENED)

        assertEquals(1, savedRows.size)
        assertNull(savedRows.single().saleId)
    }

    @Test
    fun `a succeeded change stores its details under their stable keys`() {
        saleActivityRecorder.recordSucceeded(
            activityContext(saleIds = setOf(UUID.randomUUID())),
            SaleActivityAction.NOTES_CHANGED,
            mapOf(SaleActivityDetail.BEFORE to "Ask first", SaleActivityDetail.AFTER to "Called ahead"),
        )

        assertEquals(mapOf("before" to "Ask first", "after" to "Called ahead"), savedRows.single().details)
    }

    @Test
    fun `a failed change records the failure code and message on the sale it touches`() {
        val saleId = UUID.randomUUID()

        saleActivityRecorder.recordFailed(
            activityContext(saleIds = setOf(saleId)),
            SaleActivityAction.SALE_VOIDED,
            SaleFailureCode.Sale.ALREADY_VOIDED,
            "Sale is already voided",
        )

        val row = savedRows.single()
        assertEquals(saleId, row.saleId)
        assertEquals(SaleActivityOutcome.FAILED, row.outcome)
        assertEquals("SAL04", row.failureCode)
        assertEquals("Sale is already voided", row.failureMessage)
        assertNull(row.details)
    }

    @Test
    fun `a failed change that involves a sale already in the context writes that sale once`() {
        val saleId = UUID.randomUUID()
        val otherSaleId = UUID.randomUUID()

        saleActivityRecorder.recordFailed(
            activityContext(saleIds = setOf(saleId)),
            SaleActivityAction.SALE_CONFIRMED,
            SaleFailureCode.Sale.INSUFFICIENT_STOCK,
            "Not enough stock",
            involvedSaleIds = setOf(saleId, otherSaleId),
        )

        assertEquals(setOf(saleId, otherSaleId), savedRows.map { it.saleId }.toSet())
        assertEquals(2, savedRows.size)
    }

    @Test
    fun `a failed change before the sale is saved writes one row with no sale id`() {
        saleActivityRecorder.recordFailed(
            activityContext(),
            SaleActivityAction.SALE_CONFIRMED,
            SaleFailureCode.Sale.ALREADY_VOIDED,
            "Sale is already voided",
        )

        assertEquals(1, savedRows.size)
        assertNull(savedRows.single().saleId)
    }

    private fun activityContext(saleIds: Set<UUID> = emptySet()) = SaleActivityContext(
        sessionId = UUID.randomUUID(),
        sessionRef = 7L,
        saleIds = saleIds,
    )
}
