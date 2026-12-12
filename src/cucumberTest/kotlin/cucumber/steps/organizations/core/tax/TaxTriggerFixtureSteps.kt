package app.myliberty.easy_records.cucumber.steps.organizations.core.tax

import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.PlatformKey
import app.myliberty.easy_records.cucumber.support.initialization.ModuleStateSeeder
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import io.cucumber.java.en.Given

// A start date long ago, so events dated today or earlier fall inside the trigger.
class TaxTriggerFixtureSteps(
  private val injectContext: InjectContext,
  private val apiClient: ApiClient,
  private val moduleStateSeeder: ModuleStateSeeder,
) {

  @Given("the tax type {string} has a {word} trigger paid by the payer")
  fun addPayerPaidTrigger(taxTypeName: String, triggerName: String) = addTrigger(taxTypeName, triggerName, PaidBy.PAYER)

  @Given("the tax type {string} has a {word} trigger paid by the business")
  fun addBusinessPaidTrigger(taxTypeName: String, triggerName: String) = addTrigger(taxTypeName, triggerName, PaidBy.BUSINESS)

  @Given("the tax type {string} has a {word} trigger")
  fun addTriggerWithoutAnswer(taxTypeName: String, triggerName: String) = addTrigger(taxTypeName, triggerName, null)

  @Given("sale prices are entered excluding tax")
  fun salePricesExcludeTax() =
    moduleStateSeeder.setPriceBasis(Module.SALES, TaxDirection.OUTPUT, PriceBasis.EXCLUDES_TAX)

  @Given("sale prices are entered including tax")
  fun salePricesIncludeTax() =
    moduleStateSeeder.setPriceBasis(Module.SALES, TaxDirection.OUTPUT, PriceBasis.INCLUDES_TAX)

  @Given("purchase prices are entered including tax")
  fun purchasePricesIncludeTax() =
    moduleStateSeeder.setPriceBasis(Module.INVENTORY_MANAGEMENT, TaxDirection.INPUT, PriceBasis.INCLUDES_TAX)

  private fun addTrigger(taxTypeName: String, triggerName: String, paidBy: PaidBy?) {
    val taxTypeId = injectContext.getNamed(PlatformKey.TAX_TYPE, taxTypeName)
    val paidByText = paidBy?.let { "\"${it.name}\"" } ?: "null"
    val payload = """{"taxTypeId": "$taxTypeId", "trigger": "${TaxTrigger.valueOf(triggerName).name}",
      "paidBy": $paidByText, "startDate": "2000-01-01"}"""
    val response = apiClient.post("/secured/tax-type-triggers", payload)
    check(response.statusCode == 200) { "Failed to add tax trigger: ${response.asString()}" }
  }
}
