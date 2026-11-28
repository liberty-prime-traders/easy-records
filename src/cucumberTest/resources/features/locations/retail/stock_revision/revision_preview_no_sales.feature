@consumes-from-kafka
Feature: Previewing a revision of a delivery line nobody has drawn from
  As a manager
  I want a preview of stock nobody has used to move only the payable and the inventory
  So that I can correct a delivery without worrying about any sale

  # One delivery of 30 at 12.00 against an order of 40, no sales.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Tea" exists
    And a supplier named "Acme Supplies" exists
    And the location product named "Tea" is available
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                   | quantity | unit cost |
      | {{locationProductId:Tea}} | 40       | 12.00     |
    And a delivery is recorded on the purchase with lines:
      | product                | quantity | unit cost | line |
      | {{purchaseLineId:Tea}} | 30       | 12.00     | Tea  |
    And the location product named "Tea" should have "30" on hand

  Scenario Outline: A quantity change on unused stock posts only the purchase group, never blocks and writes nothing
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Tea}}",
        "userProvidedQuantityDelivered": <quantity>,
        "unitId": "{{unitValue}}",
        "unitCost": 12.00,
        "reason": "Recounted"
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
              {"accountText": "<firstText>", "<firstSide>": <amount>},
              {"accountText": "<secondText>", "<secondSide>": <amount>}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And the location product named "Tea" should have "30" on hand

    Examples:
      | quantity | firstText                  | firstSide | secondText                 | secondSide | amount |
      | 20       | Trade Payables (decreases) | debit     | Inventory (decreases)      | credit     | 120.00 |
      | 40       | Inventory (increases)      | debit     | Trade Payables (increases) | credit     | 120.00 |
      | 0        | Trade Payables (decreases) | debit     | Inventory (decreases)      | credit     | 360.00 |

  Scenario: A line cut to a third of a piece at ten cents is worth three cents and the rounding is posted
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Tea}}",
        "userProvidedQuantityDelivered": 0.33,
        "unitId": "{{unitValue}}",
        "unitCost": 0.10,
        "reason": "Sample only"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "30 Pieces at KES 12.00 becomes 0.33 Pieces at KES 0.10.",
        "blocksSave": false,
        "transactions": [],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 359.97},
              {"accountText": "Inventory (decreases)", "credit": 359.97}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
