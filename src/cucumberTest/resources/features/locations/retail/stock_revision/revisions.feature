@consumes-from-kafka
Feature: Revising a delivery line
  As a manager
  I want to correct a delivery line's quantity or cost after it was received
  So that the stock, what we owe the supplier and the books follow the corrected line

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a payment method named "Till" exists
    And the location product named "Milk" is available
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                    | quantity | unit cost |
      | {{locationProductId:Milk}} | 10       | 5.00      |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost | line |
      | {{purchaseLineId:Milk}} | 10       | 5.00      | Milk |
    And the location product named "Milk" should have "10" on hand
    And the ledger group for "{{deliveryReference}}" should have source type "PURCHASE_DELIVERY"

  Scenario: A preview shows the ledger effect and writes nothing
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"blocksSave": false, "ledgerEntries": [{"lines": [{"debit": 20.00}, {"credit": 20.00}]}]}
      """
    And StockRevision table should have exactly 0 records in database
    And LedgerEntryGroup table should have exactly 1 records in database
    And the location product named "Milk" should have "10" on hand

  Scenario: A smaller quantity lowers the stock and what we owe, and the supplier's balance moves the other way
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"deliveredTotal": 30.00, "paymentCeiling": 50.00}
      """
    And the location product named "Milk" should have "6" on hand
    And StockRevision table should have exactly 1 records in database
    And the ledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 20.00  |
      | 001.001.003 | Inventory      | credit | 20.00  |
    And the subledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | contact                          | payable | receivable | running payable | running receivable |
      | {{supplierReference:Acme Dairy}} | 0.00    | 20.00      | 50.00           | 20.00              |
    And no "SALE_COGS_RESTATEMENT" ledger group should exist
    And the account balances should be:
      | account     | name             | balance |
      | 001.001.003 | Inventory        | 30.00   |
      | 001.001     | Current Assets   | 30.00   |
      | 001         | Assets           | 30.00   |
      | 002.001.001 | Trade Payables   | 30.00   |
      | 002.001     | Accounts Payable | 30.00   |
      | 002         | Liabilities      | 30.00   |
    And no other account should have a balance

  Scenario Outline: A changed unit cost moves the payable and the stock value by the difference
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 10,
        "unitId": "{{unitValue}}",
        "unitCost": <unit cost>,
        "reason": "Invoice corrected"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"deliveredTotal": <new total>, "paymentCeiling": <new total>}
      """
    And the location product named "Milk" should have "10" on hand
    And the ledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | account           | name           | type   | amount |
      | <debit account>   | <debit name>   | debit  | 10.00  |
      | <credit account>  | <credit name>  | credit | 10.00  |
    And the account balances should be:
      | account     | name             | balance     |
      | 001.001.003 | Inventory        | <new total> |
      | 002.001.001 | Trade Payables   | <new total> |

    Examples:
      | unit cost | new total | debit account | debit name     | credit account | credit name    |
      | 6.00      | 60.00     | 001.001.003   | Inventory      | 002.001.001    | Trade Payables |
      | 4.00      | 40.00     | 002.001.001   | Trade Payables | 001.001.003    | Inventory      |

  Scenario: A quantity and cost that leave the line total alone replace the stock layer but post nothing
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 5,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Packed in larger cases"
      }
      """
    Then the response status should be 200
    And the location product named "Milk" should have "5" on hand
    And StockRevision table should have exactly 1 records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And StockEntry table should contain exactly these records:
      """json
      [
        {"status": "REPLACED", "storageBatchSize": 10, "storageQuantityRemaining": 0, "costRemaining": 0.00},
        {
          "status": "ACTIVE", "storageBatchSize": 5, "storageQuantityRemaining": 5,
          "batchCost": 50.00, "costRemaining": 50.00, "unitCost": 10
        }
      ]
      """
    And the account balances should be:
      | account     | name             | balance |
      | 001.001.003 | Inventory        | 50.00   |
      | 001.001     | Current Assets   | 50.00   |
      | 001         | Assets           | 50.00   |
      | 002.001.001 | Trade Payables   | 50.00   |
      | 002.001     | Accounts Payable | 50.00   |
      | 002         | Liabilities      | 50.00   |
    And no other account should have a balance

  Scenario: Revising down below what was already paid leaves the purchase overpaid
    Given a payment of "40.00" is made on the purchase with "{{paymentMethodId:Till}}"
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 10,
        "unitId": "{{unitValue}}",
        "unitCost": 3.00,
        "reason": "Price dispute settled"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"deliveredTotal": 30.00, "paymentCeiling": 30.00, "paymentStatus": "OVERPAID"}
      """
    And Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {"paymentStatus": "OVERPAID"}
      """

  Scenario: A revision without a reason is refused and nothing changes
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": " "
      }
      """
    Then the response status should be 400
    And the response error message should be "Enter the reason for this change."
    And StockRevision table should have exactly 0 records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And the location product named "Milk" should have "10" on hand
