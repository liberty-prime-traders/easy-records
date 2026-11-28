@consumes-from-kafka
Feature: Previewing a revision of a weighed delivery that a later delivery can top up
  As a manager
  I want weights to be read in kilograms and grams and the exact boundary to be honoured
  So that a delivery corrected to a unit it was never entered in prices the sales to the gram

  # Loose weight: Gram, Packet = 250 Grams, Kilogram = 1,000 Grams.
  # Maize flour is counted in Kilograms. M1 is 30 at 220.00, M2 is 100 at 230.00.
  # Sale 1 takes 9.9 Kilograms (2,178.00), sale 2 takes 2.2 (484.00).
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Loose weight" with base unit "Gram" coded "lw-g" exists
    And a unit named "Packet" coded "lw-pk" equal to 250 of unit "{{unitValue:lw-g}}" exists
    And a unit named "Kilogram" coded "lw-kg" equal to 1000 of unit "{{unitValue:lw-g}}" exists
    And a product named "Maize flour" with base unit "{{unitValue:lw-kg}}" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Maize flour" is available
    And the location product "{{locationProductId:Maize flour}}" is priced at "300.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                           | quantity | unit cost | unit                |
      | {{locationProductId:Maize flour}} | 130      | 220.00    | {{unitValue:lw-kg}} |
    And a delivery is recorded on the purchase with lines:
      | product                        | quantity | unit cost | unit                | line        |
      | {{purchaseLineId:Maize flour}} | 30       | 220.00    | {{unitValue:lw-kg}} | Maize flour |
    And a delivery is recorded on the purchase with lines:
      | product                        | quantity | unit cost | unit                |
      | {{purchaseLineId:Maize flour}} | 100      | 230.00    | {{unitValue:lw-kg}} |
    And a sale session for "{{customerId:Abel Mutua}}" has "9.9" of "{{locationProductId:Maize flour}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Abel Mutua}}" has "2.2" of "{{locationProductId:Maize flour}}"
    And the sale session is confirmed
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 2178.00, "status": "ACTIVE"}, {"cogsTotal": 484.00, "status": "ACTIVE"}]
      """

  Scenario Outline: Twelve kilograms, however it is entered, moves only the second sale by one shilling
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Maize flour}}",
        "userProvidedQuantityDelivered": <quantity>,
        "unitId": "{{unitValue:<unit>}}",
        "unitCost": <unitCost>,
        "reason": "Weighed again"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "<summary>",
        "blocksSave": false,
        "transactions": [
          {
            "severity": "NOTE",
            "documentReference": "{{saleReference->1}}/{{saleLineReference->1}}",
            "description": "Sale that took 2 Kilograms 200 Grams from this delivery.",
            "effect": "^Cost of goods sold goes from KES 484\\.00 to KES 485\\.00 for the 2 Kilograms 200 Grams taken from this delivery\\. This delivery covers only 2 Kilograms 100 Grams of it at its revised cost; the other 100 Grams is priced from other deliveries at their own cost\\.$",
            "netProfitChange": -1.00
          }
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 3960.00},
              {"accountText": "Inventory (decreases)", "credit": 3960.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 1.00},
              {"accountText": "Inventory (decreases)", "credit": 1.00}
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

    Examples:
      | quantity | unit  | unitCost | summary                                                                |
      | 12       | lw-kg | 220.00   | 30 Kilograms at KES 220.00 becomes 12 Kilograms at KES 220.00.         |
      | 48       | lw-pk | 55.00    | 30 Kilograms at KES 220.00 becomes 48 Packets at KES 55.00.            |

  Scenario: Exactly the weight the sales took, plus a tenth, leaves every sale at its cost
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Maize flour}}",
        "userProvidedQuantityDelivered": 12.1,
        "unitId": "{{unitValue:lw-kg}}",
        "unitCost": 220.00,
        "reason": "Weighed again"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": false,
        "transactions": [],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 3938.00},
              {"accountText": "Inventory (decreases)", "credit": 3938.00}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
