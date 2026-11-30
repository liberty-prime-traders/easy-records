package app.myliberty.easy_records.cucumber.steps.locations.retail.stock

import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.LocationRetailKey
import app.myliberty.easy_records.cucumber.support.database.SchemaScopedRunner
import app.myliberty.easy_records.locations.business.retail.stock_revision.StockRevisionEntity
import app.myliberty.easy_records.locations.business.retail.stock_revision.StockRevisionRepository
import io.cucumber.java.en.Given

class StockRevisionSteps(
  private val stockRevisionRepository: StockRevisionRepository,
  private val schemaScopedRunner: SchemaScopedRunner,
  private val injectContext: InjectContext
) {

  // No response carries the stock revision reference, but every replayed or restored movement quotes it.
  @Given("the reference of the only stock revision is remembered")
  fun rememberOnlyStockRevisionReference() {
    val stockRevisionReference = schemaScopedRunner.run(StockRevisionEntity::class.java) {
      stockRevisionRepository.findAll().single().requiredReference()
    }
    injectContext.storeText(LocationRetailKey.STOCK_REVISION_REFERENCE, stockRevisionReference)
  }
}
