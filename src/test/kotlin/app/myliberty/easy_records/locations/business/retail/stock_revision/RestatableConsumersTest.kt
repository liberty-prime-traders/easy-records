package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.stock_revision.StockEntryConsumptionTestData.consumption
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RestatableConsumersTest {

    @Test
    fun `sales and adjustment decreases are restatable`() {
        assertDoesNotThrow {
            RestatableConsumers.requireAllRestatable(
                listOf(consumption(MovementType.SALE), consumption(MovementType.STOCK_ADJUSTMENT_DECREASE))
            )
        }
    }

    @Test
    fun `a consumer that cannot be restated is a blocking problem naming its document`() {
        val problems = RestatableConsumers.problemsOf(
            listOf(consumption(MovementType.SALE), consumption(MovementType.TRANSFER_OUT))
        )

        assertEquals(listOf("DOC1"), problems.map { it.documentReference })
        assertEquals(
            "Some of this delivery's stock was taken by this transfer. " +
                "A workflow that can automatically fix this is not yet implemented. Please contact support.",
            problems.single().description
        )
        assertEquals("This line cannot be changed.", problems.single().effect)
    }

    @Test
    fun `an opening stock revision words the blocking problem around the opening stock`() {
        val problems = RestatableConsumers.problemsOf(
            listOf(consumption(MovementType.SALE), consumption(MovementType.TRANSFER_OUT)),
            RevisionSourceWording.OPENING_STOCK
        )

        assertEquals(
            "Some of this opening stock was taken by this transfer. " +
                "A workflow that can automatically fix this is not yet implemented. Please contact support.",
            problems.single().description
        )
        assertEquals("This opening stock cannot be changed.", problems.single().effect)
    }

    @Test
    fun `any other consumer type is refused and named`() {
        val exception = assertThrows(LibertyGenericException::class.java) {
            RestatableConsumers.requireAllRestatable(
                listOf(consumption(MovementType.SALE), consumption(MovementType.TRANSFER_OUT))
            )
        }

        assertTrue(exception.message.contains("TRANSFER_OUT"))
    }
}
