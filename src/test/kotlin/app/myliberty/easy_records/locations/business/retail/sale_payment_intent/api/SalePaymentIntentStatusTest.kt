package app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SalePaymentIntentStatusTest {

    @Test
    fun `a pending intent can be confirmed or cancelled and nothing else is a legal move`() {
        val allowedMoves = SalePaymentIntentStatus.entries.flatMap { fromStatus ->
            SalePaymentIntentStatus.entries
                .filter { toStatus -> fromStatus.canMoveTo(toStatus) }
                .map { toStatus -> fromStatus to toStatus }
        }

        assertEquals(
            listOf(
                SalePaymentIntentStatus.PENDING to SalePaymentIntentStatus.CONFIRMED,
                SalePaymentIntentStatus.PENDING to SalePaymentIntentStatus.CANCELLED,
            ),
            allowedMoves,
        )
    }
}
