package app.myliberty.easy_records.cucumber.support.context

enum class OrganizationRetailKey(override val key: String) : TransientKey {
  PRODUCT("product"),
  PRODUCT_REFERENCE("productReference"),
  PRODUCT_BARCODE("productBarcode"),
  CATEGORY("category"),
  PRODUCT_GROUP("productGroup"),
  UNIT_GROUP("unitGroup"),
  UNIT_VALUE("unitValue"),
  ROOT_UNIT("rootUnit"),
  ADJUSTMENT_REASON("adjustmentReasonId")
}
