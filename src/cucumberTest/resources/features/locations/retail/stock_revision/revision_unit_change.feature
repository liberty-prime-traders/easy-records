@consumes-from-kafka
Feature: Revising a delivery line into another unit
  As a manager
  I want to re-enter a delivery line in a different unit of the same product
  So that the stock, the payable and the sales costs follow the line as it was really received

  # Bagged goods: Piece, Bale = 18 Pieces. Rice is counted in Pieces.
  # 20 Pieces at 8.00 cost 160.00. Sales of 4 and 3 Pieces cost 32.00 and 24.00 and leave 13 Pieces.
  # One Bale is 18 Pieces, so 1 Bale at 144.00 is still 8.00 a Piece but two Pieces fewer.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Bagged goods" with base unit "Piece" coded "bg-pc" exists
    And a unit named "Bale" coded "bg-bl" equal to 18 of unit "{{unitValue:bg-pc}}" exists
    And a product named "Rice 1kg" with base unit "{{unitValue:bg-pc}}" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Rice 1kg" is available
    And the location product "{{locationProductId:Rice 1kg}}" is priced at "30.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                         | quantity | unit cost | unit                |
      | {{locationProductId:Rice 1kg}}  | 50       | 8.00      | {{unitValue:bg-pc}} |
    And a delivery is recorded on the purchase with lines:
      | product                      | quantity | unit cost | unit                | line     |
      | {{purchaseLineId:Rice 1kg}}  | 20       | 8.00      | {{unitValue:bg-pc}} | Rice 1kg |
    And a sale session for "{{customerId:Abel Mutua}}" has "4" of "{{locationProductId:Rice 1kg}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Abel Mutua}}" has "3" of "{{locationProductId:Rice 1kg}}"
    And the sale session is confirmed
    And the location product named "Rice 1kg" should have "13" on hand
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 32.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "ACTIVE"}
      ]
      """

  Scenario: One bale at the same piece cost only lowers the stock and the payable, and no sale is restated
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Rice 1kg}}",
        "userProvidedQuantityDelivered": 1,
        "unitId": "{{unitValue:bg-bl}}",
        "unitCost": 144.00,
        "reason": "Received as one bale"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "20 Pieces at KES 8.00 becomes 1 Bale at KES 144.00.",
        "blocksSave": false,
        "transactions": []
      }
      """
    And response contains details:
      """json
      {
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 16.00},
              {"accountText": "Inventory (decreases)", "credit": 16.00}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Rice 1kg" should have "13" on hand

  Scenario: Saving the bale line leaves 11 pieces, and the sales keep their cost
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Rice 1kg}}",
        "userProvidedQuantityDelivered": 1,
        "unitId": "{{unitValue:bg-bl}}",
        "unitCost": 144.00,
        "reason": "Received as one bale"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"deliveredTotal": 144.00, "paymentCeiling": 400.00}
      """
    And the location product named "Rice 1kg" should have "11" on hand
    And StockRevision table should have exactly 1 records in database
    And the ledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 16.00  |
      | 001.001.003 | Inventory      | credit | 16.00  |
    And no "SALE_COGS_RESTATEMENT" ledger group should exist
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 32.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "ACTIVE"}
      ]
      """
    And the account balances should be:
      | account     | name           | balance |
      | 001.001.003 | Inventory      | 88.00   |
      | 002.001.001 | Trade Payables | 144.00  |

  Scenario: One bale at a dearer piece cost restates both sales
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Rice 1kg}}",
        "userProvidedQuantityDelivered": 1,
        "unitId": "{{unitValue:bg-bl}}",
        "unitCost": 180.00,
        "reason": "Bale priced at 10.00 a piece"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "20 Pieces at KES 8.00 becomes 1 Bale at KES 180.00.",
        "blocksSave": false,
        "transactions": [
          {"documentReference": "{{saleReference->0}}/{{saleLineReference->0}}", "netProfitChange": -8.00},
          {"documentReference": "{{saleReference->1}}/{{saleLineReference->1}}", "netProfitChange": -6.00}
        ]
      }
      """
    And response contains details:
      """json
      {
        "transactions": [
          {"effect": "^Cost of goods sold goes from KES 32\\.00 to KES 40\\.00 .*All of it is priced at this delivery's revised cost\\.$"},
          {"effect": "^Cost of goods sold goes from KES 24\\.00 to KES 30\\.00 .*$"}
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
