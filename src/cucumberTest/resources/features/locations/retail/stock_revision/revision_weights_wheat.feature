@consumes-from-kafka
Feature: Previewing a revision of a weighed delivery that nothing else can top up
  As a manager
  I want a weight that cannot cover the sales to be refused in kilograms and grams
  So that I know how much to correct before the sales are blamed

  # Loose weight: Gram, Kilogram = 1,000 Grams. Wheat flour is counted in Kilograms.
  # One delivery of 30 Kilograms at 220.00. Sale 1 takes 9.9 Kilograms (2,178.00), sale 2 takes 2.2 (484.00).
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Loose weight" with base unit "Gram" coded "lw-g" exists
    And a unit named "Kilogram" coded "lw-kg" equal to 1000 of unit "{{unitValue:lw-g}}" exists
    And a product named "Wheat flour" with base unit "{{unitValue:lw-kg}}" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Wheat flour" is available
    And the location product "{{locationProductId:Wheat flour}}" is priced at "300.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                           | quantity | unit cost | unit                |
      | {{locationProductId:Wheat flour}} | 30       | 220.00    | {{unitValue:lw-kg}} |
    And a delivery is recorded on the purchase with lines:
      | product                        | quantity | unit cost | unit                | line        |
      | {{purchaseLineId:Wheat flour}} | 30       | 220.00    | {{unitValue:lw-kg}} | Wheat flour |
    And a sale session for "{{customerId:Abel Mutua}}" has "9.9" of "{{locationProductId:Wheat flour}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Abel Mutua}}" has "2.2" of "{{locationProductId:Wheat flour}}"
    And the sale session is confirmed

  Scenario: Twelve kilograms cannot cover the second sale and the guidance counts in kilograms and grams
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Wheat flour}}",
        "userProvidedQuantityDelivered": 12,
        "unitId": "{{unitValue:lw-kg}}",
        "unitCost": 20.00,
        "reason": "Weighed again"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "30 Kilograms at KES 220.00 becomes 12 Kilograms at KES 20.00.",
        "blocksSave": true,
        "blocksSaveCount": 1,
        "transactions": [
          {
            "severity": "BLOCKS_SAVE",
            "documentReference": "{{saleReference->1}}",
            "description": "Sale that took 2 Kilograms 200 Grams of Wheat flour from this delivery.",
            "effect": "After your change only 2 Kilograms 100 Grams of it could be covered."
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
              {"text": "{{saleReference->1}}", "emphasis": true},
              {"text": "12 Kilograms 100 Grams", "emphasis": true},
              {"text": "12 Kilograms", "emphasis": true}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 2178.00, "status": "ACTIVE"}, {"cogsTotal": 484.00, "status": "ACTIVE"}]
      """

  Scenario: Twelve kilograms and a tenth covers both sales and the cheaper cost gives both profits back
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Wheat flour}}",
        "userProvidedQuantityDelivered": 12.1,
        "unitId": "{{unitValue:lw-kg}}",
        "unitCost": 20.00,
        "reason": "Weighed again"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": false,
        "transactions": [
          {"documentReference": "{{saleReference->0}}/{{saleLineReference->0}}", "netProfitChange": 1980.00},
          {"documentReference": "{{saleReference->1}}/{{saleLineReference->1}}", "netProfitChange": 440.00}
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 6358.00},
              {"accountText": "Inventory (decreases)", "credit": 6358.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Inventory (increases)", "debit": 2420.00},
              {"accountText": "Cost of Goods Sold (decreases)", "credit": 2420.00}
            ]
          }
        ]
      }
      """
    And response contains details:
      """json
      {
        "transactions": [
          {"effect": "^Cost of goods sold goes from KES 2,178\\.00 to KES 198\\.00 .*$"},
          {"effect": "^Cost of goods sold goes from KES 484\\.00 to KES 44\\.00 .*$"}
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
