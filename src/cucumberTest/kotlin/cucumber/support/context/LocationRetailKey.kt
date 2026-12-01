package app.myliberty.easy_records.cucumber.support.context

enum class LocationRetailKey(override val key: String) : TransientKey {
  LOCATION_PRODUCT("locationProductId"),
  LOCATION_PRODUCT_REFERENCE("locationProductReference"),
  PURCHASE("purchaseId"),
  PURCHASE_REFERENCE("purchaseReference"),
  PURCHASE_LINE("purchaseLineId"),
  PURCHASE_LINE_REFERENCE("purchaseLineReference"),
  DELIVERY("deliveryId"),
  DELIVERY_REFERENCE("deliveryReference"),
  DELIVERY_LINE("deliveryLineId"),
  DELIVERY_LINE_REFERENCE("deliveryLineReference"),
  STOCK_REVISION_REFERENCE("stockRevisionReference"),
  SUPPLIER_PAYMENT("supplierPaymentId"),
  SUPPLIER_PAYMENT_REFERENCE("supplierPaymentReference"),
  SALE_SESSION("saleSessionId"),
  SALE("saleId"),
  SALE_REFERENCE("saleReference"),
  SALE_LINE("saleLineId"),
  SALE_LINE_REFERENCE("saleLineReference"),
  STOCK_TRANSFER_LINE_REFERENCE("stockTransferLineReference"),
  LOCATION_NAME("locationName")
}
