package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineUpdateDto
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.UUID

@WithDefaultOrganizationSession
class PurchaseSessionRequestDtosTest {

  private val objectMapper = jacksonObjectMapper().findAndRegisterModules()
  private val id = UUID.randomUUID()

  @Test
  fun `line requests read userProvidedQuantityOrdered on the wire`() {
    val addition = objectMapper.readValue(
      """{"locationProductId":"$id","userProvidedQuantityOrdered":3}""",
      PurchaseSessionLineAddDto::class.java,
    )
    val update = objectMapper.readValue(
      """{"identity":{"transientId":"$id"},"userProvidedQuantityOrdered":5,"unitId":"$id","unitCost":10.50}""",
      PurchaseSessionLineUpdateDto::class.java,
    )

    assertEquals(BigDecimal("3"), addition.userProvidedQuantityOrdered.toBigDecimal())
    assertEquals(BigDecimal("5"), update.userProvidedQuantityOrdered.toBigDecimal())
  }

  @Test
  fun `line requests do not accept the quantityOrdered alias`() {
    assertThrows(Exception::class.java) {
      objectMapper.readValue(
        """{"locationProductId":"$id","quantityOrdered":3}""",
        PurchaseSessionLineAddDto::class.java,
      )
    }
    assertThrows(Exception::class.java) {
      objectMapper.readValue(
        """{"identity":{"transientId":"$id"},"quantityOrdered":5,"unitId":"$id","unitCost":10.50}""",
        PurchaseSessionLineUpdateDto::class.java,
      )
    }
  }
}
