package app.myliberty.easy_records.cucumber.support.context

enum class PlatformKey(override val key: String) : TransientKey {
  JURISDICTION_TYPE("jurisdictionType"),
  JURISDICTION("jurisdiction"),
  TAX_TYPE("taxType"),
  JURISDICTION_TAX_TYPE("jurisdictionTaxType"),
  USER("userId")
}
