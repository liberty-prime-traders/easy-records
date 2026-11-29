@consumes-from-kafka
Feature: Voiding a supplier payment
  As a buyer
  I want to void a payment recorded by mistake
  So that the purchase owes what it did before and the books return to where they were

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a product named "Bread" exists
    And a supplier named "Acme Dairy" exists
    And the location product named "Milk" is available
    And the location product named "Bread" is available
    And a payment method named "Till" exists
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                     | quantity | unit cost |
      | {{locationProductId:Milk}}  | 10       | 5.00      |
      | {{locationProductId:Bread}} | 12       | 2.50      |
    And a delivery is recorded on the purchase with lines:
      | product                  | quantity | unit cost |
      | {{purchaseLineId:Milk}}  | 10       | 5.00      |
      | {{purchaseLineId:Bread}} | 12       | 2.50      |
    And a payment of "80.00" is made on the purchase with "{{paymentMethodId:Till}}"
    And the ledger group for "{{supplierPaymentReference}}" should have source type "SUPPLIER_PAYMENT"

  Scenario: Voiding a payment reopens the purchase, reverses the posting and restores what we owe
    When I POST to /secured/supplier-payments/void with payload:
      """json
      {"supplierPaymentId": "{{supplierPaymentId}}", "reason": "Paid the wrong supplier"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "referenceNumber": "{{supplierPaymentReference}}",
        "amount": 80.00,
        "voidedReason": "Paid the wrong supplier",
        "updatedPurchasePaymentStatus": "UNPAID"
      }
      """
    And SupplierPaymentVoid table should have exactly 1 records in database
    And Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {"paymentStatus": "UNPAID"}
      """
    And the ledger entries of source type "SUPPLIER_PAYMENT_VOID" for "{{supplierPaymentReference}}" should be exactly:
      | account     | name           | type   | amount |
      | 001.001.001 | Cash           | debit  | 80.00  |
      | 002.001.001 | Trade Payables | credit | 80.00  |
    And the subledger entries of source type "SUPPLIER_PAYMENT_VOID" for "{{supplierPaymentReference}}" should be exactly:
      | contact                          | payable | receivable | running payable | running receivable |
      | {{supplierReference:Acme Dairy}} | 80.00   | 0.00       | 160.00          | 80.00              |
    And the account balances should be:
      | account     | name             | balance |
      | 001.001.003 | Inventory        | 80.00   |
      | 001.001.001 | Cash             | 0.00    |
      | 001.001     | Current Assets   | 80.00   |
      | 001         | Assets           | 80.00   |
      | 002.001.001 | Trade Payables   | 80.00   |
      | 002.001     | Accounts Payable | 80.00   |
      | 002         | Liabilities      | 80.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children
    And LedgerEntryGroup table should have exactly 3 records in database
    When I GET from /secured/supplier-payments with query parameters:
      | purchaseId | {{purchaseId}} |
    Then response contains details:
      """json
      [
        {
          "referenceNumber": "{{supplierPaymentReference}}",
          "amount": 80.00,
          "paymentMethod": "Till",
          "voidedReason": "Paid the wrong supplier"
        }
      ]
      """

  Scenario: A payment cannot be voided twice
    Given I POST to /secured/supplier-payments/void with payload:
      """json
      {"supplierPaymentId": "{{supplierPaymentId}}", "reason": "Paid the wrong supplier"}
      """
    And the ledger entries of source type "SUPPLIER_PAYMENT_VOID" for "{{supplierPaymentReference}}" should be exactly:
      | account     | name           | type   | amount |
      | 001.001.001 | Cash           | debit  | 80.00  |
      | 002.001.001 | Trade Payables | credit | 80.00  |
    When I POST to /secured/supplier-payments/void with payload:
      """json
      {"supplierPaymentId": "{{supplierPaymentId}}", "reason": "Second attempt"}
      """
    Then the response status should be 400
    And the response error message should be "Payment {{supplierPaymentReference}} has already been voided"
    And SupplierPaymentVoid table should have exactly 1 records in database
    And LedgerEntryGroup table should have exactly 3 records in database

  Scenario: A payment that does not exist cannot be voided
    When I POST to /secured/supplier-payments/void with payload:
      """json
      {"supplierPaymentId": "00000000-0000-0000-0000-000000000000", "reason": "No such payment"}
      """
    Then the response status should be 400
    And the response error message should be "Attempted to Update non-existent record"
    And SupplierPaymentVoid table should have exactly 0 records in database
    And SupplierPayment table should have exactly 1 records in database
    And LedgerEntryGroup table should have exactly 2 records in database
    And Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {"paymentStatus": "FULLY_SETTLED"}
      """
