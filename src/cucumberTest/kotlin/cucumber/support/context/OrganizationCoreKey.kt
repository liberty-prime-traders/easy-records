package app.myliberty.easy_records.cucumber.support.context

enum class OrganizationCoreKey(override val key: String) : TransientKey {
  CONTACT("contact"),
  CONTACT_REFERENCE("contactReference"),
  SUPPLIER("supplierId"),
  SUPPLIER_REFERENCE("supplierReference"),
  CUSTOMER("customerId"),
  CUSTOMER_REFERENCE("customerReference"),
  LOAN("loan"),
  LOAN_REFERENCE("loanReference"),
  REPAYMENT("repayment"),
  REPAYMENT_REFERENCE("repaymentReference"),
  ORG_TAX_TYPE("orgTaxType"),
  TAX_RATE("taxRate"),
  TAX_ACCOUNT("taxAccount"),
  MANUAL_JOURNAL("manualJournal"),
  MANUAL_JOURNAL_REVERSAL("manualJournalReversal"),
  SELECTED_EXPENSE_TYPE("selectedExpenseType"),
  EXPENSE_REFERENCE("expenseReference"),
  OPENING_SETTLEMENT("openingSettlementId"),
  OPENING_SETTLEMENT_REFERENCE("openingSettlementReference"),
  PAYMENT_METHOD("paymentMethodId"),
  OTHER_LOCATION("otherLocationId")
}
