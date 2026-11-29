@consumes-from-kafka
Feature: Paying several purchases of one supplier at once
  As a buyer
  I want to settle a supplier's open purchases with one payment
  So that the oldest purchases are cleared first and each one carries its own payment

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
      | product                    | quantity | unit cost |
      | {{locationProductId:Milk}} | 10       | 5.00      |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost |
      | {{purchaseLineId:Milk}} | 10       | 5.00      |
    And the ledger group for "{{deliveryReference}}" should have source type "PURCHASE_DELIVERY"
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                     | quantity | unit cost |
      | {{locationProductId:Bread}} | 12       | 2.50      |
    And a delivery is recorded on the purchase with lines:
      | product                  | quantity | unit cost |
      | {{purchaseLineId:Bread}} | 12       | 2.50      |
    And the ledger group for "{{deliveryReference}}" should have source type "PURCHASE_DELIVERY"

  Scenario: The payable purchases of a supplier are listed oldest first with what is still owed
    When I POST to /secured/purchases/bulk-payment/search with payload:
      """json
      {"supplierId": "{{supplierId:Acme Dairy}}", "orderedFrom": "{{twoDaysAgo}}", "orderedBefore": "{{dayAhead}}"}
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      [
        {
          "referenceNumber": "{{purchaseReference->0}}",
          "purchaseStatus": "FULLY_DELIVERED",
          "orderedTotal": 50.00,
          "paymentCeiling": 50.00,
          "paidTotal": 0,
          "payable": 50.00,
          "paymentStatus": "UNPAID"
        },
        {
          "referenceNumber": "{{purchaseReference->1}}",
          "purchaseStatus": "FULLY_DELIVERED",
          "orderedTotal": 30.00,
          "paymentCeiling": 30.00,
          "paidTotal": 0,
          "payable": 30.00,
          "paymentStatus": "UNPAID"
        }
      ]
      """

  Scenario: One payment clears the oldest purchase first and part-pays the next, each with its own payment
    When I POST to /secured/purchases/bulk-payment with payload:
      """json
      {
        "supplierId": "{{supplierId:Acme Dairy}}",
        "purchaseIds": ["{{purchaseId->0}}", "{{purchaseId->1}}"],
        "amount": 60.00,
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "paymentDate": "{{now}}",
        "notes": "Weekly run"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      [
        {
          "referenceNumber": "{{purchaseReference->0}}",
          "paidTotal": 50.00,
          "payable": 0,
          "paymentStatus": "FULLY_SETTLED",
          "appliedAmount": 50.00
        },
        {
          "referenceNumber": "{{purchaseReference->1}}",
          "paidTotal": 10.00,
          "payable": 20.00,
          "paymentStatus": "PARTIALLY_SETTLED",
          "appliedAmount": 10.00
        }
      ]
      """
    And I remember the response field "paymentReferenceNumber[0]" as "supplierPaymentReference"
    And I remember the response field "paymentReferenceNumber[1]" as "supplierPaymentReference"
    And SupplierPayment table should have exactly 2 records in database
    And Purchase should exist in database with id {{purchaseId->0}} and options:
      """json
      {"paymentStatus": "FULLY_SETTLED"}
      """
    And Purchase should exist in database with id {{purchaseId->1}} and options:
      """json
      {"paymentStatus": "PARTIALLY_SETTLED"}
      """
    And the ledger entries for "{{supplierPaymentReference->0}}" should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 50.00  |
      | 001.001.001 | Cash           | credit | 50.00  |
    And the ledger entries for "{{supplierPaymentReference->1}}" should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 10.00  |
      | 001.001.001 | Cash           | credit | 10.00  |
    And the account balances should be:
      | account     | name             | balance |
      | 001.001.003 | Inventory        | 80.00   |
      | 001.001.001 | Cash             | -60.00  |
      | 001.001     | Current Assets   | 20.00   |
      | 001         | Assets           | 20.00   |
      | 002.001.001 | Trade Payables   | 20.00   |
      | 002.001     | Accounts Payable | 20.00   |
      | 002         | Liabilities      | 20.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children
    When I GET from /secured/contacts
    Then response contains item with details:
      """json
      {
        "referenceNumber": "{{supplierReference:Acme Dairy}}",
        "payableBalance": 80,
        "receivableBalance": 60,
        "netBalance": 20
      }
      """
    When I POST to /secured/purchases/bulk-payment/search with payload:
      """json
      {"supplierId": "{{supplierId:Acme Dairy}}", "orderedFrom": "{{twoDaysAgo}}", "orderedBefore": "{{dayAhead}}"}
      """
    Then response contains details with exact lists in order:
      """json
      [
        {
          "referenceNumber": "{{purchaseReference->1}}",
          "paidTotal": 10.00,
          "payable": 20.00,
          "paymentStatus": "PARTIALLY_SETTLED"
        }
      ]
      """

  Scenario: A bulk payment above the total payable is refused and nothing is written
    When I POST to /secured/purchases/bulk-payment with payload:
      """json
      {
        "supplierId": "{{supplierId:Acme Dairy}}",
        "purchaseIds": ["{{purchaseId->0}}", "{{purchaseId->1}}"],
        "amount": 80.01,
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "paymentDate": "{{now}}"
      }
      """
    Then the response status should be 400
    And the response error message should be "Amount KES 80.01 exceeds the total payable of KES 80.00"
    And SupplierPayment table should have exactly 0 records in database
    And Purchase should exist in database with id {{purchaseId->0}} and options:
      """json
      {"paymentStatus": "UNPAID"}
      """
    And Purchase should exist in database with id {{purchaseId->1}} and options:
      """json
      {"paymentStatus": "UNPAID"}
      """
    And LedgerEntryGroup table should have exactly 2 records in database
