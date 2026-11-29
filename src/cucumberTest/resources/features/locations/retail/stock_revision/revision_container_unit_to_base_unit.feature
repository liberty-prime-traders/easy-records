@consumes-from-kafka
Feature: Previewing a revision from a large container unit to a smaller base unit
  As a manager
  I want a delivery corrected from a large container unit to the base unit to price sales read in fractions of it
  So that a sale of a fraction of the base unit is restated by what it really took out of the delivery

  # Liquids: Millilitre, Bottle = 750 Millilitres, Litre = 1,000 Millilitres, Jerrycan = 20,000 Millilitres.
  # Cooking oil is counted in Litres. 5 Jerrycans at 2,400.00 is 100 Litres for 12,000.00, so a Litre costs 120.00.
  # Sales of 2.25 Litres (three Bottles) and 7.25 Litres cost 270.00 and 870.00.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Liquids" with base unit "Millilitre" coded "lq-ml" exists
    And a unit named "Bottle" coded "lq-bt" equal to 750 of unit "{{unitValue:lq-ml}}" exists
    And a unit named "Litre" coded "lq-l" equal to 1000 of unit "{{unitValue:lq-ml}}" exists
    And a unit named "Jerrycan" coded "lq-jc" equal to 20000 of unit "{{unitValue:lq-ml}}" exists
    And a product named "Cooking oil" with base unit "{{unitValue:lq-l}}" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Cooking oil" is available
    And the location product "{{locationProductId:Cooking oil}}" is priced at "150.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                           | quantity | unit cost | unit                |
      | {{locationProductId:Cooking oil}} | 10       | 2400.00   | {{unitValue:lq-jc}} |
    And a delivery is recorded on the purchase with lines:
      | product                        | quantity | unit cost | unit                | line        |
      | {{purchaseLineId:Cooking oil}} | 5        | 2400.00   | {{unitValue:lq-jc}} | Cooking oil |
    And a sale session for "{{customerId:Abel Mutua}}" has "2.25" of "{{locationProductId:Cooking oil}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Abel Mutua}}" has "7.25" of "{{locationProductId:Cooking oil}}"
    And the sale session is confirmed
    And the location product named "Cooking oil" should have "90.5" on hand
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 270.00, "status": "ACTIVE"}, {"cogsTotal": 870.00, "status": "ACTIVE"}]
      """

  Scenario: Thirty litres at a dearer litre restates both sales and lowers what we owe
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Cooking oil}}",
        "userProvidedQuantityDelivered": 30,
        "unitId": "{{unitValue:lq-l}}",
        "unitCost": 130.00,
        "reason": "Counted in litres"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "5 Jerrycans at KES 2,400.00 becomes 30 Litres at KES 130.00.",
        "blocksSave": false,
        "transactions": [
          {
            "documentReference": "{{saleReference->0}}/{{saleLineReference->0}}",
            "description": "Sale that took 2 Litres 250 Millilitres from this delivery.",
            "netProfitChange": -22.50
          },
          {
            "documentReference": "{{saleReference->1}}/{{saleLineReference->1}}",
            "description": "Sale that took 7 Litres 250 Millilitres from this delivery.",
            "netProfitChange": -72.50
          }
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 8100.00},
              {"accountText": "Inventory (decreases)", "credit": 8100.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 95.00},
              {"accountText": "Inventory (decreases)", "credit": 95.00}
            ]
          }
        ]
      }
      """
    And response contains details:
      """json
      {
        "transactions": [
          {"effect": "^Cost of goods sold goes from KES 270\\.00 to KES 292\\.50 .*$"},
          {"effect": "^Cost of goods sold goes from KES 870\\.00 to KES 942\\.50 .*$"}
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Cooking oil" should have "90.5" on hand
