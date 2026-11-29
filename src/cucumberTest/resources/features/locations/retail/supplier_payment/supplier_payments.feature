@consumes-from-kafka
Feature: Paying a supplier
  As a buyer
  I want to record what I pay a supplier against a purchase
  So that the purchase shows how much is settled and the books show cash out and the payable cleared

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

  Scenario: Paying the full delivered total settles the purchase and clears what we owe
    Given a delivery is recorded on the purchase with lines:
      | product                  | quantity | unit cost |
      | {{purchaseLineId:Milk}}  | 10       | 5.00      |
      | {{purchaseLineId:Bread}} | 12       | 2.50      |
    And the ledger group for "{{deliveryReference}}" should have source type "PURCHASE_DELIVERY"
    When I POST to /secured/supplier-payments with payload:
      """json
      {
        "purchaseId": "{{purchaseId}}",
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 80.00,
        "paymentDate": "{{now}}",
        "notes": "Settled in full"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "purchaseReferenceNumber": "{{purchaseReference}}",
        "paymentMethod": "Till",
        "supplier": "Acme Dairy",
        "amount": 80.00,
        "notes": "Settled in full",
        "updatedPurchasePaymentStatus": "FULLY_SETTLED"
      }
      """
    When the supplier payment in the response is remembered
    Then SupplierPayment should exist in database with id {{supplierPaymentId}} and options:
      """json
      {"amount": 80.00, "paymentMethodAccountCode": "001.001.001", "notes": "Settled in full"}
      """
    And Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {"paymentStatus": "FULLY_SETTLED"}
      """
    And the ledger group for "{{supplierPaymentReference}}" should have source type "SUPPLIER_PAYMENT"
    And the ledger entries for "{{supplierPaymentReference}}" should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 80.00  |
      | 001.001.001 | Cash           | credit | 80.00  |
    And the subledger entries for "{{supplierPaymentReference}}" should be exactly:
      | contact                          | payable | receivable | running payable | running receivable |
      | {{supplierReference:Acme Dairy}} | 0.00    | 80.00      | 80.00           | 80.00              |
    And the account balances should be:
      | account     | name             | balance |
      | 001.001.003 | Inventory        | 80.00   |
      | 001.001.001 | Cash             | -80.00  |
      | 001.001     | Current Assets   | 0.00    |
      | 001         | Assets           | 0.00    |
      | 002.001.001 | Trade Payables   | 0.00    |
      | 002.001     | Accounts Payable | 0.00    |
      | 002         | Liabilities      | 0.00    |
    And no other account should have a balance
    And every parent account should equal the sum of its children
    When I GET from /secured/contacts
    Then response contains item with details:
      """json
      {
        "referenceNumber": "{{supplierReference:Acme Dairy}}",
        "payableBalance": 80,
        "receivableBalance": 80,
        "netBalance": 0
      }
      """

  Scenario: A part payment leaves the purchase partly settled and the remainder owed
    Given a delivery is recorded on the purchase with lines:
      | product                  | quantity | unit cost |
      | {{purchaseLineId:Milk}}  | 10       | 5.00      |
      | {{purchaseLineId:Bread}} | 12       | 2.50      |
    And the ledger group for "{{deliveryReference}}" should have source type "PURCHASE_DELIVERY"
    When I POST to /secured/supplier-payments with payload:
      """json
      {
        "purchaseId": "{{purchaseId}}",
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 30.00,
        "paymentDate": "{{now}}"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"amount": 30.00, "updatedPurchasePaymentStatus": "PARTIALLY_SETTLED"}
      """
    When the supplier payment in the response is remembered
    Then Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {"paymentStatus": "PARTIALLY_SETTLED"}
      """
    And the ledger entries for "{{supplierPaymentReference}}" should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 30.00  |
      | 001.001.001 | Cash           | credit | 30.00  |
    And the subledger entries for "{{supplierPaymentReference}}" should be exactly:
      | contact                          | payable | receivable | running payable | running receivable |
      | {{supplierReference:Acme Dairy}} | 0.00    | 30.00      | 80.00           | 30.00              |
    And the account balances should be:
      | account     | name             | balance |
      | 001.001.003 | Inventory        | 80.00   |
      | 001.001.001 | Cash             | -30.00  |
      | 001.001     | Current Assets   | 50.00   |
      | 001         | Assets           | 50.00   |
      | 002.001.001 | Trade Payables   | 50.00   |
      | 002.001     | Accounts Payable | 50.00   |
      | 002         | Liabilities      | 50.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children
    When I GET from /secured/contacts
    Then response contains item with details:
      """json
      {
        "referenceNumber": "{{supplierReference:Acme Dairy}}",
        "payableBalance": 80,
        "receivableBalance": 30,
        "netBalance": 50
      }
      """

  Scenario: Once everything is delivered a payment above what is still owed is refused and nothing is written
    Given a delivery is recorded on the purchase with lines:
      | product                  | quantity | unit cost |
      | {{purchaseLineId:Milk}}  | 10       | 5.00      |
      | {{purchaseLineId:Bread}} | 12       | 2.50      |
    And the ledger group for "{{deliveryReference}}" should have source type "PURCHASE_DELIVERY"
    And a payment of "50.00" is made on the purchase with "{{paymentMethodId:Till}}"
    And the ledger group for "{{supplierPaymentReference}}" should have source type "SUPPLIER_PAYMENT"
    When I POST to /secured/supplier-payments with payload:
      """json
      {
        "purchaseId": "{{purchaseId}}",
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 30.01,
        "paymentDate": "{{now}}"
      }
      """
    Then the response status should be 400
    And the response error message should be "Payment of KES 30.01 would exceed the remaining balance of KES 30.00"
    And SupplierPayment table should have exactly 1 records in database
    And LedgerEntryGroup table should have exactly 2 records in database
    And Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {"paymentStatus": "PARTIALLY_SETTLED"}
      """
    When I POST to /secured/supplier-payments with payload:
      """json
      {
        "purchaseId": "{{purchaseId}}",
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 30.00,
        "paymentDate": "{{now}}"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"amount": 30.00, "updatedPurchasePaymentStatus": "FULLY_SETTLED"}
      """
    And SupplierPayment table should have exactly 2 records in database
    And Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {"paymentStatus": "FULLY_SETTLED"}
      """

  Scenario: While an order is only partly delivered the whole order total can be paid and the purchase shows as settled
    Given a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost |
      | {{purchaseLineId:Milk}} | 4        | 5.00      |
    When I POST to /secured/supplier-payments with payload:
      """json
      {
        "purchaseId": "{{purchaseId}}",
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 80.00,
        "paymentDate": "{{now}}"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"amount": 80.00, "updatedPurchasePaymentStatus": "FULLY_SETTLED"}
      """
    When the supplier payment in the response is remembered
    Then SupplierPayment should exist in database with id {{supplierPaymentId}} and options:
      """json
      {"amount": 80.00}
      """
    And Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {"paymentStatus": "FULLY_SETTLED"}
      """
    And the ledger entries for "{{supplierPaymentReference}}" should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 80.00  |
      | 001.001.001 | Cash           | credit | 80.00  |

  Scenario: Before delivery a payment above the order total is accepted and marks the purchase overpaid
    When I POST to /secured/supplier-payments with payload:
      """json
      {
        "purchaseId": "{{purchaseId}}",
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 80.01,
        "paymentDate": "{{now}}"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"amount": 80.01, "updatedPurchasePaymentStatus": "OVERPAID"}
      """
    When the supplier payment in the response is remembered
    Then SupplierPayment should exist in database with id {{supplierPaymentId}} and options:
      """json
      {"amount": 80.01}
      """
    And Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {"paymentStatus": "OVERPAID"}
      """
    And the ledger entries for "{{supplierPaymentReference}}" should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 80.01  |
      | 001.001.001 | Cash           | credit | 80.01  |

  Scenario: A payment against one delivery cannot go past that delivery's own balance
    Given a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost |
      | {{purchaseLineId:Milk}} | 4        | 5.00      |
    And a delivery is recorded on the purchase with lines:
      | product                  | quantity | unit cost |
      | {{purchaseLineId:Milk}}  | 6        | 5.00      |
      | {{purchaseLineId:Bread}} | 12       | 2.50      |
    And the ledger group for "{{deliveryReference->0}}" should have source type "PURCHASE_DELIVERY"
    And the ledger group for "{{deliveryReference->1}}" should have source type "PURCHASE_DELIVERY"
    When I POST to /secured/supplier-payments with payload:
      """json
      {
        "purchaseId": "{{purchaseId}}",
        "deliveryId": "{{deliveryId->0}}",
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 20.01,
        "paymentDate": "{{now}}"
      }
      """
    Then the response status should be 400
    And the response error message should be "Payment of KES 20.01 would exceed the remaining delivery balance of KES 20.00"
    And SupplierPayment table should have exactly 0 records in database
    And LedgerEntryGroup table should have exactly 2 records in database
    When I POST to /secured/supplier-payments with payload:
      """json
      {
        "purchaseId": "{{purchaseId}}",
        "deliveryId": "{{deliveryId->0}}",
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 20.00,
        "paymentDate": "{{now}}"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "amount": 20.00,
        "deliveryReferenceNumber": "{{deliveryReference->0}}",
        "updatedPurchasePaymentStatus": "PARTIALLY_SETTLED"
      }
      """
    When the supplier payment in the response is remembered
    Then the ledger group for "{{supplierPaymentReference}}" should have source type "SUPPLIER_PAYMENT"
    When I POST to /secured/supplier-payments with payload:
      """json
      {
        "purchaseId": "{{purchaseId}}",
        "deliveryId": "{{deliveryId->0}}",
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 0.01,
        "paymentDate": "{{now}}"
      }
      """
    Then the response status should be 400
    And the response error message should be "Payment of KES 0.01 would exceed the remaining delivery balance of KES 0.00"
    And SupplierPayment table should have exactly 1 records in database
    And LedgerEntryGroup table should have exactly 3 records in database
