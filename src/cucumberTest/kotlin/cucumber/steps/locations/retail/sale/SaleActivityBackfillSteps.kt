package app.myliberty.easy_records.cucumber.steps.locations.retail.sale

import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.database.SchemaScopedRunner
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityEntity
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityRepository
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import org.mockito.Mockito.reset
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SaleActivityBackfillSteps(
  private val saleActivityRepository: SaleActivityRepository,
  private val schemaScopedRunner: SchemaScopedRunner,
  private val injectContext: InjectContext,
) {

  @Given("sale activity recording is switched back on")
  fun switchSaleActivityRecordingBackOn() {
    reset(saleActivityRepository)
  }

  @Then("the Sale activity rows of sale {string} should share one session")
  fun checkRowsShareOneSession(rawSaleId: String) = inSaleActivitySchema {
    val saleActivityEntities = saleActivityRepository.findBySaleId(UUID.fromString(injectContext.inject(rawSaleId)))
    assertTrue(saleActivityEntities.isNotEmpty(), "Sale $rawSaleId has no activity rows")
    assertEquals(1, saleActivityEntities.map { it.sessionId }.distinct().size, "Rows of $rawSaleId span sessions")
    assertEquals(1, saleActivityEntities.map { it.sessionRef }.distinct().size, "Rows of $rawSaleId span session refs")
  }

  @Then("the Sale activity rows of sales {string} and {string} should be in different sessions")
  fun checkSalesHaveDifferentSessions(rawFirstSaleId: String, rawSecondSaleId: String) = inSaleActivitySchema {
    val firstSaleEntities = saleActivityRepository.findBySaleId(UUID.fromString(injectContext.inject(rawFirstSaleId)))
    val secondSaleEntities = saleActivityRepository.findBySaleId(UUID.fromString(injectContext.inject(rawSecondSaleId)))
    assertTrue(firstSaleEntities.isNotEmpty() && secondSaleEntities.isNotEmpty(), "Both sales need activity rows")
    assertNotEquals(firstSaleEntities.first().sessionId, secondSaleEntities.first().sessionId)
    assertNotEquals(firstSaleEntities.first().sessionRef, secondSaleEntities.first().sessionRef)
  }

  private fun inSaleActivitySchema(assertions: () -> Unit) =
    schemaScopedRunner.run(SaleActivityEntity::class.java, assertions)
}
