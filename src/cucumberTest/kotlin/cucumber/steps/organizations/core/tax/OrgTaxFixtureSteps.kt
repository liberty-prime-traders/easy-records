package app.myliberty.easy_records.cucumber.steps.organizations.core.tax

import io.cucumber.java.en.Given
import io.cucumber.java.en.When
import app.myliberty.easy_records.cucumber.fixtures.platform.JurisdictionTaxTypeFixtureBuilder
import app.myliberty.easy_records.cucumber.fixtures.platform.TaxTypeFixtureBuilder
import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.organizations.business.core.account.api.AccountChildCreateRequest
import app.myliberty.easy_records.organizations.business.core.account.api.SystemAccount
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeInsertDto
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxRecoveryType
import java.util.UUID
import app.myliberty.easy_records.cucumber.support.context.OrganizationCoreKey
import app.myliberty.easy_records.cucumber.support.context.PlatformKey

class OrgTaxFixtureSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext,
  private val taxTypeFixtureBuilder: TaxTypeFixtureBuilder,
  private val jurisdictionTaxTypeFixtureBuilder: JurisdictionTaxTypeFixtureBuilder,
  private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
) {

  @Given("a non-recoverable tax type named {string} exists")
  fun createNonRecoverableTaxType(taxTypeName: String) {
    val taxTypeId = taxTypeFixtureBuilder.createNamed(
      name = taxTypeName,
      taxRecoveryType = TaxRecoveryType.NON_RECOVERABLE,
    )
    injectContext.storeNamed(PlatformKey.TAX_TYPE, taxTypeName, taxTypeId)
  }

  @Given("the tax type {string} applies in the jurisdiction {string}")
  fun linkTaxTypeToJurisdiction(taxTypeName: String, jurisdictionName: String) {
    val jurisdictionId = injectContext.getNamed(PlatformKey.JURISDICTION, jurisdictionName)
    val taxTypeId = injectContext.getNamed(PlatformKey.TAX_TYPE, taxTypeName)
    val linkId = jurisdictionTaxTypeFixtureBuilder.link(taxTypeId, jurisdictionId)
    injectContext.storeNamedText(PlatformKey.JURISDICTION_TAX_TYPE, "$jurisdictionName - $taxTypeName", linkId.toString())
  }

  @Given("the tax type {string} is stopped in the jurisdiction {string}")
  fun stopTaxTypeInJurisdiction(taxTypeName: String, jurisdictionName: String) {
    val jurisdictionId = injectContext.getNamed(PlatformKey.JURISDICTION, jurisdictionName)
    val taxTypeId = injectContext.getNamed(PlatformKey.TAX_TYPE, taxTypeName)
    jurisdictionTaxTypeFixtureBuilder.stop(taxTypeId, jurisdictionId)
  }

  @Given("a payable tax account named {string} exists")
  fun createPayableTaxAccount(accountName: String) {
    val accountCode = createChildAccount(accountName, SystemAccount.TAX_PAYABLE.code)
    injectContext.storeNamedText(OrganizationCoreKey.TAX_ACCOUNT, accountName, accountCode)
  }

  @Given("a recoverable tax account named {string} exists")
  fun createRecoverableTaxAccount(accountName: String) {
    val accountCode = createChildAccount(accountName, SystemAccount.TAX_RECOVERABLE.code)
    injectContext.storeNamedText(OrganizationCoreKey.TAX_ACCOUNT, accountName, accountCode)
  }

  @Given("the organization has registered {string} with payable {string} and recoverable {string}")
  fun registerOrgTaxTypeWithRecoverable(taxLabel: String, payableAccountName: String, recoverableAccountName: String) {
    postOrgTaxType(taxLabel, payableAccountName, recoverableAccountName)
  }

  @Given("the organization has registered {string} with payable {string}")
  fun registerOrgTaxTypeWithoutRecoverable(taxLabel: String, payableAccountName: String) {
    postOrgTaxType(taxLabel, payableAccountName, recoverableAccountName = null)
  }

  @When("I DELETE the {word} default tax category of {string}")
  fun deleteDefaultTaxCategoryWithStatus(status: String, taxLabel: String) {
    val orgTaxTypeId = injectContext.getNamedText(OrganizationCoreKey.ORG_TAX_TYPE, taxLabel)
    val listResponse = apiClient.get("/secured/org-tax-type-default-categories/all")
    val defaultCategoryId = listResponse.jsonPath()
      .getString("find { it.orgJurisdictionTaxTypeId == '$orgTaxTypeId' && it.status == '$status' }.id")
    checkNotNull(defaultCategoryId) { "No $status default tax category for '$taxLabel'" }
    apiClient.delete("/secured/org-tax-type-default-categories/$defaultCategoryId")
  }

  private fun postOrgTaxType(taxLabel: String, payableAccountName: String, recoverableAccountName: String?) {
    val jurisdictionTaxTypeLabelValue = injectContext.getNamedText(PlatformKey.JURISDICTION_TAX_TYPE, taxLabel)
    val jurisdictionTaxTypeId = UUID.fromString(jurisdictionTaxTypeLabelValue)
    val payableAccountCode = injectContext.getNamedText(OrganizationCoreKey.TAX_ACCOUNT, payableAccountName)
    val recoverableAccountCode = recoverableAccountName?.let {
      injectContext.getNamedText(OrganizationCoreKey.TAX_ACCOUNT, it)
    }
    val insertDto = OrgJurisdictionTaxTypeInsertDto(
      jurisdictionTaxTypeId = jurisdictionTaxTypeId,
      payableAccountCode = payableAccountCode,
      recoverableAccountCode = recoverableAccountCode,
      defaultTaxCategory = initialTaxCategoryOf(jurisdictionTaxTypeId),
    )
    val response = apiClient.post("/secured/org-tax-types", listOf(insertDto))
    check(response.statusCode == 200) { "Failed to register org tax type: ${response.asString()}" }
    injectContext.storeNamedText(OrganizationCoreKey.ORG_TAX_TYPE, taxLabel, response.jsonPath().getString("[0].id"))
  }

  private fun initialTaxCategoryOf(jurisdictionTaxTypeId: UUID): TaxCategory? {
    val supportedTaxCategories = jurisdictionTaxTypeFetcher.getSupportedTaxCategories(jurisdictionTaxTypeId)
    return if (TaxCategory.STANDARD in supportedTaxCategories) TaxCategory.STANDARD else supportedTaxCategories.singleOrNull()
  }

  private fun createChildAccount(accountName: String, parentAccountCode: String): String {
    val response = apiClient.post(
      "/secured/accounts/child",
      AccountChildCreateRequest(parentAccountCode = parentAccountCode, name = accountName),
    )
    check(response.statusCode == 200) { "Failed to create tax account: ${response.asString()}" }
    return response.jsonPath().getString("code")
  }
}
