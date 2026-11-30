package app.myliberty.easy_records.cucumber.steps.organizations.core

import app.myliberty.easy_records.cucumber.fixtures.organizations.core.PaymentMethodFixtureBuilder
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.OrganizationCoreKey
import io.cucumber.java.en.Given

class PaymentMethodSteps(
  private val paymentMethodFixtureBuilder: PaymentMethodFixtureBuilder,
  private val injectContext: InjectContext
) {

  @Given("a payment method named {string} exists")
  fun createNamedPaymentMethod(name: String) {
    val paymentMethodId = paymentMethodFixtureBuilder.createNamed(name)
    injectContext.store(OrganizationCoreKey.PAYMENT_METHOD, paymentMethodId)
    injectContext.storeNamed(OrganizationCoreKey.PAYMENT_METHOD, name, paymentMethodId)
  }
}
