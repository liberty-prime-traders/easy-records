@consumes-from-kafka
Feature: Refused revisions of declared opening stock
  As a manager
  I want a revision that changes nothing, or uses a unit outside the product, to be refused
  So that nothing is saved and the reason is stated


  # Cartoned goods: Piece, Pack = 6 Pieces, Carton = 24 Pieces. Bar soap is counted in its base unit, the Carton.
  # Storage is in Pieces. A total is quantity x pieces per quantity unit x unit cost / pieces per cost unit, to the cent.
  # Declared: 2 Cartons at 120.00 a Carton is 48 Pieces worth 240.00.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Cartoned goods" with base unit "Piece" coded "cg-pc" exists
    And a unit named "Pack" coded "cg-pk" equal to 6 of unit "{{unitValue:cg-pc}}" exists
    And a unit named "Carton" coded "cg-ct" equal to 24 of unit "{{unitValue:cg-pc}}" exists
    And a product named "Bar soap" with base unit "{{unitValue:cg-ct}}" exists
    And the location product named "Bar soap" is available
    And a unit group named "Liquids" with base unit "Litre" coded "lq-l" exists
    And opening stock is declared:
      | product                        | quantity | unit                | unit cost | cost unit           |
      | {{locationProductId:Bar soap}} | 2        | {{unitValue:cg-ct}} | 120.00    | {{unitValue:cg-ct}} |
    And the ledger group for "{{openingStockReference}}" should have source type "OPENING_STOCK"
    And the location product named "Bar soap" should show "2 Cartons" as its opening stock costing "240.00"
    And the location product named "Bar soap" should show "2 Cartons" on hand
    And the account "001.001.003" balance should be "240.00"

  Scenario: The same quantity and unit priced per another unit to the same total is nothing to revise
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 2,
        "quantityUnitId": "{{unitValue:cg-ct}}",
        "unitCost": 5.00,
        "costUnitId": "{{unitValue:cg-pc}}",
        "reason": "Recounted"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 1 thing needs fixing."
    And response contains details:
      """json
      {
        "body": [
          {
            "documentReference": "{{openingStockReference}}",
            "description": "The quantity, unit and cost match the current opening stock.",
            "effect": "There is nothing to revise."
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "status": "ACTIVE",
          "storageBatchSize": 48, "storageQuantityRemaining": 48, "batchCost": 240.00, "costRemaining": 240.00
        }
      ]
      """
    And no "OPENING_STOCK_REVISION" ledger group should exist

  Scenario Outline: A unit from another unit group is refused whether it is the quantity unit or the cost unit
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 3,
        "quantityUnitId": "{{unitValue:<quantity unit>}}",
        "unitCost": 10.00,
        "costUnitId": "{{unitValue:<cost unit>}}",
        "reason": "Recounted"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 1 thing needs fixing."
    And response contains details:
      """json
      {
        "body": [
          {
            "documentReference": "{{openingStockReference}}",
            "description": "The unit must belong to the same unit group as the product's base unit",
            "effect": "Nothing can be saved."
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Bar soap" should show "2 Cartons" as its opening stock costing "240.00"

    Examples:
      | quantity unit | cost unit |
      | lq-l          | cg-ct     |
      | cg-ct         | lq-l      |
