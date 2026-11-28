@consumes-from-kafka
Feature: Revising a delivery line after its stock was sold
  As a manager
  I want a corrected delivery line to restate the cost of the sales that used its stock
  So that the cost of goods sold, the stock value and what we owe the supplier all follow the corrected line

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
    And the location product named "Milk" should have "10" on hand
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 50       | 9.00      |
    And the location product named "Milk" should have "60" on hand
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And the location product named "Milk" should have "53" on hand

  Scenario: Correcting the line to 6 at 10.00 moves the cost of both sales, the stock value and the payable
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Supplier corrected the invoice"
      }
      """
    Then the response status should be 200
    And the location product named "Milk" should have "49" on hand
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 32.00, "status": "REPLACED"},
        {"cogsTotal": 40.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "REPLACED"},
        {"cogsTotal": 29.00, "status": "ACTIVE"}
      ]
      """
    And the ledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | account     | name             | type   | amount |
      | 002.001.001 | Trade Payables   | debit  | 20.00  |
      | 001.001.003 | Inventory        | credit | 20.00  |
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 13.00  |
      | 001.001.003 | Inventory          | credit | 13.00  |
    And the account balances should be:
      | account         | name               | balance |
      | 001.001.003     | Inventory          | 441.00  |
      | 001.001.002.001 | Trade Receivables  | 70.00   |
      | 001.001.002     | Accounts Receivable | 70.00  |
      | 001.001         | Current Assets     | 511.00  |
      | 001             | Assets             | 511.00  |
      | 002.001.001     | Trade Payables     | 510.00  |
      | 002.001         | Accounts Payable   | 510.00  |
      | 002             | Liabilities        | 510.00  |
      | 004.001.001     | Gross Sales        | 70.00   |
      | 004.001         | Sales Revenue      | 70.00   |
      | 004             | Revenue            | 70.00   |
      | 005.001.001     | Cost of Goods Sold | 69.00   |
      | 005.001         | Cost of Goods      | 69.00   |
      | 005             | Expenses           | 69.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children

  Scenario: Voiding a sale after the revision gives back the restated cost
    Given I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Supplier corrected the invoice"
      }
      """
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 13.00  |
      | 001.001.003 | Inventory          | credit | 13.00  |
    When the sale is voided with reason "Customer cancelled"
    Then the location product named "Milk" should have "52" on hand
    And the ledger entries of source type "SALE_VOID" for "{{saleReference->1}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | credit | 30.00  |
      | 004.001.001     | Gross Sales        | debit  | 30.00  |
      | 001.001.003     | Inventory          | debit  | 29.00  |
      | 005.001.001     | Cost of Goods Sold | credit | 29.00  |
    And the account balances should be:
      | account         | name                | balance |
      | 001.001.003     | Inventory           | 470.00  |
      | 001.001.002.001 | Trade Receivables   | 40.00   |
      | 001.001.002     | Accounts Receivable | 40.00   |
      | 001.001         | Current Assets      | 510.00  |
      | 001             | Assets              | 510.00  |
      | 002.001.001     | Trade Payables      | 510.00  |
      | 002.001         | Accounts Payable    | 510.00  |
      | 002             | Liabilities         | 510.00  |
      | 004.001.001     | Gross Sales         | 40.00   |
      | 004.001         | Sales Revenue       | 40.00   |
      | 004             | Revenue             | 40.00   |
      | 005.001.001     | Cost of Goods Sold  | 40.00   |
      | 005.001         | Cost of Goods       | 40.00   |
      | 005             | Expenses            | 40.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children

  Scenario: The product sales report shows the restated cost and only the restated cost
    Given I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Supplier corrected the invoice"
      }
      """
    When I POST to /secured/sales/product-report/summary with payload:
      """json
      {
        "locationProductIds": ["{{locationProductId:Milk}}"],
        "from": "{{dayAgo}}",
        "before": "{{dayAhead}}"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      [{"productName": "Milk", "lineCount": 2, "grossSales": 70.00, "netSales": 70.00, "cogs": 69.00, "grossProfit": 1.00}]
      """
