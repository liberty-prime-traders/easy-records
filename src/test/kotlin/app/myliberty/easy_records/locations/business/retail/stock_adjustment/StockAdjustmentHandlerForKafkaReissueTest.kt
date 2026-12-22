package app.myliberty.easy_records.locations.business.retail.stock_adjustment

import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.context.ApplicationEventPublisher
import java.util.Optional
import java.util.UUID

class StockAdjustmentHandlerForKafkaReissueTest {

    private val stockAdjustmentRepository = mock(StockAdjustmentRepository::class.java)
    private val eventPublisher = mock(ApplicationEventPublisher::class.java)
    private val stockAdjustmentHandlerForKafka = StockAdjustmentHandlerForKafka(stockAdjustmentRepository, eventPublisher)

    @Test
    fun `reissuing an unknown stock adjustment is refused and publishes nothing`() {
        val missingStockAdjustmentId = UUID.randomUUID()
        `when`(stockAdjustmentRepository.findById(missingStockAdjustmentId)).thenReturn(Optional.empty())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockAdjustmentHandlerForKafka.reissue(missingStockAdjustmentId)
        }

        assertTrue(refusal.message.contains("Stock adjustment $missingStockAdjustmentId not found"))
        verifyNoInteractions(eventPublisher)
    }
}
