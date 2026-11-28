package app.myliberty.easy_records.cucumber.support.context

sealed interface ContextKey {
  val key: String
}

enum class PersistentKey(override val key: String) : ContextKey {
  ORGANIZATION("organization"),
  LOCATION("location")
}

enum class TransientKey(override val key: String) : ContextKey {
  PRODUCT("product"),
  CATEGORY("category"),
  PRODUCT_GROUP("productGroup"),
  UNIT_GROUP("unitGroup"),
  UNIT_VALUE("unitValue"),
  ROOT_UNIT("rootUnit"),
  CONTACT("contact"),
  CONTACT_REFERENCE("contactReference"),
  LOAN("loan"),
  LOAN_REFERENCE("loanReference"),
  REPAYMENT("repayment"),
  REPAYMENT_REFERENCE("repaymentReference"),
  JURISDICTION_TYPE("jurisdictionType"),
  JURISDICTION("jurisdiction"),
  TAX_TYPE("taxType"),
  TAX_RATE("taxRate"),
  JURISDICTION_TAX_TYPE("jurisdictionTaxType"),
  ORG_TAX_TYPE("orgTaxType"),
  TAX_ACCOUNT("taxAccount"),
  MANUAL_JOURNAL("manualJournal"),
  MANUAL_JOURNAL_REVERSAL("manualJournalReversal"),
  SELECTED_EXPENSE_TYPE("selectedExpenseType"),
  SUPPLIER("supplierId"),
  SUPPLIER_REFERENCE("supplierReference"),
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
  PAYMENT_METHOD("paymentMethodId"),
  SUPPLIER_PAYMENT("supplierPaymentId"),
  SUPPLIER_PAYMENT_REFERENCE("supplierPaymentReference"),
  CUSTOMER("customerId"),
  CUSTOMER_REFERENCE("customerReference"),
  SALE_SESSION("saleSessionId"),
  SALE("saleId"),
  SALE_REFERENCE("saleReference"),
  SALE_LINE("saleLineId"),
  SALE_LINE_REFERENCE("saleLineReference"),
  SALE_PAYMENT("salePaymentId"),
  ADJUSTMENT_REASON("adjustmentReasonId"),
  SALE_ADJUSTMENT_IDENTITY("saleAdjustmentIdentity"),
  SALE_LINE_IDENTITY("saleLineIdentity"),
  SEARCH_CURSOR("searchCursor"),
}
