@consumes-from-kafka
Feature: Previewing a revision of a delivery received in cartons, with cents that do not divide evenly
  As a manager
  I want a cost per piece that does not divide evenly to be restated without losing a cent
  So that the cost of goods sold and the stock value still add up to what we paid

  # Cartoned goods: Piece, Pack = 6 Pieces, Carton = 24 Pieces, Pallet = 960 Pieces.
  # Bar soap is counted in Pieces. 5 Cartons at 100.00 is 120 Pieces for 500.00, so a Piece costs 4.1666...
  # Sales of 7, 5 and 100 Pieces cost 29.17, 20.83 and 416.67 and leave 8 Pieces worth 33.33.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Cartoned goods" with base unit "Piece" coded "cg-pc" exists
    And a unit named "Pack" coded "cg-pk" equal to 6 of unit "{{unitValue:cg-pc}}" exists
    And a unit named "Carton" coded "cg-ct" equal to 24 of unit "{{unitValue:cg-pc}}" exists
    And a unit named "Pallet" coded "cg-pl" equal to 960 of unit "{{unitValue:cg-pc}}" exists
    And a product named "Bar soap" with base unit "{{unitValue:cg-pc}}" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Bar soap" is available
    And the location product "{{locationProductId:Bar soap}}" is priced at "30.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                        | quantity | unit cost | unit                |
      | {{locationProductId:Bar soap}} | 2000     | 4.00      | {{unitValue:cg-pc}} |
    And a delivery is recorded on the purchase with lines:
      | product                     | quantity | unit cost | unit                | line     |
      | {{purchaseLineId:Bar soap}} | 5        | 100.00    | {{unitValue:cg-ct}} | Bar soap |
    And a sale session for "{{customerId:Abel Mutua}}" has "7" of "{{locationProductId:Bar soap}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Abel Mutua}}" has "5" of "{{locationProductId:Bar soap}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Abel Mutua}}" has "100" of "{{locationProductId:Bar soap}}"
    And the sale session is confirmed
    And the location product named "Bar soap" should have "8" on hand
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 29.17, "status": "ACTIVE"},
        {"cogsTotal": 20.83, "status": "ACTIVE"},
        {"cogsTotal": 416.67, "status": "ACTIVE"}
      ]
      """

  Scenario: A dearer carton restates all three sales and the cents still add up
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Bar soap}}",
        "userProvidedQuantityDelivered": 5,
        "unitId": "{{unitValue:cg-ct}}",
        "unitCost": 110.00,
        "reason": "Supplier raised the price"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "5 Cartons at KES 100.00 becomes 5 Cartons at KES 110.00.",
        "blocksSave": false,
        "transactions": [
          {"documentReference": "{{saleReference->0}}/{{saleLineReference->0}}", "netProfitChange": -2.91},
          {"documentReference": "{{saleReference->1}}/{{saleLineReference->1}}", "netProfitChange": -2.09},
          {"documentReference": "{{saleReference->2}}/{{saleLineReference->2}}", "netProfitChange": -41.66}
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Inventory (increases)", "debit": 50.00},
              {"accountText": "Trade Payables (increases)", "credit": 50.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 46.66},
              {"accountText": "Inventory (decreases)", "credit": 46.66}
            ]
          }
        ]
      }
      """
    And response contains details:
      """json
      {
        "transactions": [
          {"effect": "^Cost of goods sold goes from KES 29\\.17 to KES 32\\.08 .*All of it is priced at this delivery's revised cost\\.$"},
          {"effect": "^Cost of goods sold goes from KES 20\\.83 to KES 22\\.92 .*$"},
          {"effect": "^Cost of goods sold goes from KES 416\\.67 to KES 458\\.33 .*$"}
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database

  Scenario: Twenty packs at the same piece cost change nothing, and one pallet at a lower piece cost gives profit back
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Bar soap}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue:cg-pk}}",
        "unitCost": 25.00,
        "reason": "Entered in packs"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "5 Cartons at KES 100.00 becomes 20 Packs at KES 25.00.",
        "blocksSave": false,
        "transactions": [],
        "ledgerEntries": []
      }
      """
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Bar soap}}",
        "userProvidedQuantityDelivered": 1,
        "unitId": "{{unitValue:cg-pl}}",
        "unitCost": 576.00,
        "reason": "Entered as one pallet"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "5 Cartons at KES 100.00 becomes 1 Pallet at KES 576.00.",
        "blocksSave": false,
        "transactions": [
          {"documentReference": "{{saleReference->0}}/{{saleLineReference->0}}", "netProfitChange": 24.97},
          {"documentReference": "{{saleReference->1}}/{{saleLineReference->1}}", "netProfitChange": 17.83},
          {"documentReference": "{{saleReference->2}}/{{saleLineReference->2}}", "netProfitChange": 356.67}
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Inventory (increases)", "debit": 76.00},
              {"accountText": "Trade Payables (increases)", "credit": 76.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Inventory (increases)", "debit": 399.47},
              {"accountText": "Cost of Goods Sold (decreases)", "credit": 399.47}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
