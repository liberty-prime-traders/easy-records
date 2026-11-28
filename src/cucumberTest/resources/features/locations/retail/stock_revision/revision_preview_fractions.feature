@consumes-from-kafka
Feature: Previewing a revision to a fraction of a piece
  As a manager
  I want a quantity with decimals to be covered or refused exactly as the stock a sale took
  So that I can correct a delivery to the real weight without the preview rounding the sale away

  # One delivery of 20 at 10.00, one sale of 2.5 (cost 25.00).
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Ginger" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Ginger" is available
    And the location product "{{locationProductId:Ginger}}" is priced at "15.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                      | quantity | unit cost |
      | {{locationProductId:Ginger}} | 20       | 10.00     |
    And a delivery is recorded on the purchase with lines:
      | product                   | quantity | unit cost | line   |
      | {{purchaseLineId:Ginger}} | 20       | 10.00     | Ginger |
    And a sale session for "{{customerId:Abel Mutua}}" has "2.5" of "{{locationProductId:Ginger}}"
    And the sale session is confirmed
    And the location product named "Ginger" should have "17.5" on hand

  Scenario Outline: A quantity that still covers the sale changes only the purchase group
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Ginger}}",
        "userProvidedQuantityDelivered": <quantity>,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Weighed again"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": false,
        "blocksSaveCount": 0,
        "transactions": [],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": <amount>},
              {"accountText": "Inventory (decreases)", "credit": <amount>}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 25.00, "status": "ACTIVE"}]
      """

    Examples:
      | quantity | amount |
      | 12.5     | 75.00  |
      | 2.5      | 175.00 |

  Scenario: A quantity a tenth below what the sale took blocks the save and names both quantities
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Ginger}}",
        "userProvidedQuantityDelivered": 2.4,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Weighed again"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": true,
        "blocksSaveCount": 1,
        "transactions": [
          {
            "severity": "BLOCKS_SAVE",
            "documentReference": "{{saleReference->0}}",
            "description": "Sale that took 2.5 Pieces of Ginger from this delivery.",
            "effect": "After your change only 2.4 Pieces of it could be covered."
          }
        ],
        "ledgerEntries": []
      }
      """
    And response contains details:
      """json
      {
        "guidance": [
          {
            "segments": [
              {"text": "{{saleReference->0}}", "emphasis": true},
              {"text": "2.5 Pieces", "emphasis": true},
              {"text": "2.4 Pieces", "emphasis": true}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Ginger" should have "17.5" on hand
