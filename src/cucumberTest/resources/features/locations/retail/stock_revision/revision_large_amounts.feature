@consumes-from-kafka
Feature: Previewing a revision of a delivery in a very large unit, with large amounts
  As a manager
  I want a delivery received in a very large unit to be restated with exact amounts
  So that thousands of shillings are neither rounded nor lost

  # Bulk weight: Gram, Kilogram = 1,000 Grams, Tonne = 1,000,000 Grams. Charcoal is counted in Kilograms.
  # 20 Tonnes at 30,000.00 is 20,000 Kilograms for 600,000.00, so a Kilogram costs 30.00.
  # The sale of 2,350 Kilograms (2.35 Tonnes) costs 70,500.00.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Bulk weight" with base unit "Gram" coded "bw-g" exists
    And a unit named "Kilogram" coded "bw-kg" equal to 1000 of unit "{{unitValue:bw-g}}" exists
    And a unit named "Tonne" coded "bw-t" equal to 1000000 of unit "{{unitValue:bw-g}}" exists
    And a product named "Charcoal" with base unit "{{unitValue:bw-kg}}" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Charcoal" is available
    And the location product "{{locationProductId:Charcoal}}" is priced at "40.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                        | quantity | unit cost | unit               |
      | {{locationProductId:Charcoal}} | 100      | 30000.00  | {{unitValue:bw-t}} |
    And a delivery is recorded on the purchase with lines:
      | product                     | quantity | unit cost | unit               | line     |
      | {{purchaseLineId:Charcoal}} | 20       | 30000.00  | {{unitValue:bw-t}} | Charcoal |
    And a sale session for "{{customerId:Abel Mutua}}" has "2350" of "{{locationProductId:Charcoal}}"
    And the sale session is confirmed
    And the location product named "Charcoal" should have "17650" on hand
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 70500.00, "status": "ACTIVE"}]
      """

  Scenario: Eighteen tonnes at a dearer tonne restates the sale and lowers what we owe by 33,000.00
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Charcoal}}",
        "userProvidedQuantityDelivered": 18,
        "unitId": "{{unitValue:bw-t}}",
        "unitCost": 31500.00,
        "reason": "Weighed at the depot"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "20 Tonnes at KES 30,000.00 becomes 18 Tonnes at KES 31,500.00.",
        "blocksSave": false,
        "transactions": [
          {
            "documentReference": "{{saleReference->0}}/{{saleLineReference->0}}",
            "description": "Sale that took 2,350 Kilograms from this delivery.",
            "netProfitChange": -3525.00
          }
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 33000.00},
              {"accountText": "Inventory (decreases)", "credit": 33000.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 3525.00},
              {"accountText": "Inventory (decreases)", "credit": 3525.00}
            ]
          }
        ]
      }
      """
    And response contains details:
      """json
      {
        "transactions": [
          {"effect": "^Cost of goods sold goes from KES 70,500\\.00 to KES 74,025\\.00 .*$"}
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Charcoal" should have "17650" on hand
