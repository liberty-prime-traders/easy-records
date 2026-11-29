@consumes-from-kafka
Feature: Revising the replacement of a delivery line that was already revised
  As a manager
  I want a second correction to apply to the latest line only
  So that the cost of the sales moves again once, and the stock value stays what the last line says

  # Milk: 10 at 8.00, then 50 at 9.00. Sales of 4 and 3 cost 32.00 and 24.00.
  # The first line is revised to 6 at 10.00 (sales 40.00 and 29.00), then its replacement to 6 at 11.00 (44.00 and 31.00).
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                    | quantity | unit cost |
      | {{locationProductId:Milk}} | 10       | 8.00      |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost | line |
      | {{purchaseLineId:Milk}} | 10       | 8.00      | Milk |
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 50       | 9.00      |
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Counted again at the gate"
      }
      """
    And the response status should be 200
    And I remember the response field "deliveries.lines.flatten().find { it.status == 'ACTIVE' }.id" as "latestLineId"
    And the location product named "Milk" should have "49" on hand

  Scenario: The crossed-out line cannot be revised again, and nothing more is written
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 11.00,
        "reason": "Second try on the old line"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 1 thing needs fixing."
    And response contains details:
      """json
      {
        "body": [
          {
            "documentReference": "{{deliveryLineReference:Milk}}",
            "description": "This delivery line has already been changed.",
            "effect": "Change its latest line instead."
          }
        ]
      }
      """
    And StockRevision table should have exactly 1 records in database
    And the location product named "Milk" should have "49" on hand
    And the ledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 20.00  |
      | 001.001.003 | Inventory      | credit | 20.00  |

  Scenario: Previewing the latest line at 11.00 restates both sales again
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{latestLineId}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 11.00,
        "reason": "Supplier raised the price again"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "6 Pieces at KES 10.00 becomes 6 Pieces at KES 11.00.",
        "blocksSave": false,
        "transactions": [
          {"documentReference": "{{saleReference->0}}/{{saleLineReference->0}}", "netProfitChange": -4.00},
          {"documentReference": "{{saleReference->1}}/{{saleLineReference->1}}", "netProfitChange": -2.00}
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Inventory (increases)", "debit": 6.00},
              {"accountText": "Trade Payables (increases)", "credit": 6.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 6.00},
              {"accountText": "Inventory (decreases)", "credit": 6.00}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 1 records in database

  Scenario: Saving the second revision moves the payable and the cost of sales by 6.00 and leaves the stock value alone
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{latestLineId}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 11.00,
        "reason": "Supplier raised the price again"
      }
      """
    Then the response status should be 200
    And the location product named "Milk" should have "49" on hand
    And StockRevision table should have exactly 2 records in database
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 32.00, "status": "REPLACED"},
        {"cogsTotal": 40.00, "status": "REPLACED"},
        {"cogsTotal": 44.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "REPLACED"},
        {"cogsTotal": 29.00, "status": "REPLACED"},
        {"cogsTotal": 31.00, "status": "ACTIVE"}
      ]
      """
    And the account balances should be:
      | account         | name                | balance |
      | 001.001.003     | Inventory           | 441.00  |
      | 001.001.002.001 | Trade Receivables   | 70.00   |
      | 001.001.002     | Accounts Receivable | 70.00   |
      | 001.001         | Current Assets      | 511.00  |
      | 001             | Assets              | 511.00  |
      | 002.001.001     | Trade Payables      | 516.00  |
      | 002.001         | Accounts Payable    | 516.00  |
      | 002             | Liabilities         | 516.00  |
      | 004.001.001     | Gross Sales         | 70.00   |
      | 004.001         | Sales Revenue       | 70.00   |
      | 004             | Revenue             | 70.00   |
      | 005.001.001     | Cost of Goods Sold  | 75.00   |
      | 005.001         | Cost of Goods       | 75.00   |
      | 005             | Expenses            | 75.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children

  Scenario: Voiding the later sale after the second revision gives back its latest cost
    Given I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{latestLineId}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 11.00,
        "reason": "Supplier raised the price again"
      }
      """
    When the sale is voided with reason "Customer cancelled"
    Then the location product named "Milk" should have "52" on hand
    And the ledger entries of source type "SALE_VOID" for "{{saleReference->1}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | credit | 30.00  |
      | 004.001.001     | Gross Sales        | debit  | 30.00  |
      | 001.001.003     | Inventory          | debit  | 31.00  |
      | 005.001.001     | Cost of Goods Sold | credit | 31.00  |
    And the account balances should be:
      | account     | name               | balance |
      | 001.001.003 | Inventory          | 472.00  |
      | 005.001.001 | Cost of Goods Sold | 44.00   |
