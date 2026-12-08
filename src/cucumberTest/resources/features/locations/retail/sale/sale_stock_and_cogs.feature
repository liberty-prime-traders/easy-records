@consumes-from-kafka
Feature: What a sale costs when stock came in at different prices
  As a manager
  I want a sale to use the oldest stock first and cost itself from the layers it used
  So that the cost of goods sold follows what was actually paid for the stock

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 5        | 4.00      |
      | 10       | 6.00      |
    And the location product named "Milk" should have "15" on hand
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 7}]}
      """

  Scenario: A sale larger than the oldest layer uses all of it and the rest from the next layer
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And I remember the response field "referenceNumber" as "saleReference"
    And the Redis sale session {{saleSessionId}} is not stored
    And the location product named "Milk" should have "8" on hand
    And the ledger entries for "{{saleReference}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | debit  | 70.00  |
      | 004.001.001     | Gross Sales        | credit | 70.00  |
      | 005.001.001     | Cost of Goods Sold | debit  | 32.00  |
      | 001.001.003     | Inventory          | credit | 32.00  |
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 32.00, "status": "ACTIVE"}]
      """
    And the account balances should be:
      | account         | name               | balance |
      | 001.001.003     | Inventory          | 48.00   |
      | 001.001.002.001 | Trade Receivables  | 70.00   |
      | 001.001.002     | Accounts Receivable | 70.00  |
      | 001.001         | Current Assets     | 118.00  |
      | 001             | Assets             | 118.00  |
      | 002.001.001     | Trade Payables     | 80.00   |
      | 002.001         | Accounts Payable   | 80.00   |
      | 002             | Liabilities        | 80.00   |
      | 004.001.001     | Gross Sales        | 70.00   |
      | 004.001         | Sales Revenue      | 70.00   |
      | 004             | Revenue            | 70.00   |
      | 005.001.001     | Cost of Goods Sold | 32.00   |
      | 005.001         | Cost of Goods      | 32.00   |
      | 005             | Expenses           | 32.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"}
      ]
      """

  Scenario: The next sale carries on from the part-used layer at that layer's cost
    Given I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And the location product named "Milk" should have "8" on hand
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}]}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And I remember the response field "referenceNumber" as "saleReference"
    And the Redis sale session {{saleSessionId}} is not stored
    And the location product named "Milk" should have "4" on hand
    And the ledger entries for "{{saleReference}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | debit  | 40.00  |
      | 004.001.001     | Gross Sales        | credit | 40.00  |
      | 005.001.001     | Cost of Goods Sold | debit  | 24.00  |
      | 001.001.003     | Inventory          | credit | 24.00  |
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 32.00, "status": "ACTIVE"}, {"cogsTotal": 24.00, "status": "ACTIVE"}]
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"}
      ]
      """
