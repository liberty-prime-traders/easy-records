@consumes-from-kafka
Feature: Revising a delivery line against the exact edge of what two large drafts hold
  As a manager
  I want a revision that would leave less than the drafts hold to be blocked, and one that leaves exactly that to pass
  So that the edge is one piece wide and discarding a draft frees the revision

  # Sugar 1kg: 20 at 8.00, then 50 at 9.00. Sales of 4 and 3 leave 63. Draft 1 holds 40 and Draft 2 holds 20.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Sugar 1kg" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Sugar 1kg" is available
    And the location product "{{locationProductId:Sugar 1kg}}" is priced at "15.00"
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                         | quantity | unit cost |
      | {{locationProductId:Sugar 1kg}} | 100      | 8.00      |
    And a delivery is recorded on the purchase with lines:
      | product                      | quantity | unit cost | line      |
      | {{purchaseLineId:Sugar 1kg}} | 20       | 8.00      | Sugar 1kg |
    And stock of "{{locationProductId:Sugar 1kg}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 50       | 9.00      |
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Sugar 1kg}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Sugar 1kg}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "40" of "{{locationProductId:Sugar 1kg}}"
    And the sale session is saved as a draft
    And a sale session for "{{customerId:Mara Traders}}" has "20" of "{{locationProductId:Sugar 1kg}}"
    And the sale session is saved as a draft
    And the location product named "Sugar 1kg" should have "63" on hand
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 40},
        {"saleId": "{{saleId->3}}", "storageQuantityReserved": 20}
      ]
      """

  Scenario: Ten pieces leave 53 and block the save naming both drafts
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sugar 1kg}}",
        "userProvidedQuantityDelivered": 10,
        "unitId": "{{unitValue}}",
        "unitCost": 8.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": true,
        "blocksSaveCount": 2,
        "warningCount": 0,
        "transactions": [
          {
            "severity": "BLOCKS_SAVE",
            "documentReference": "{{saleReference->2}} (draft)",
            "description": "Draft sale holding 40 Pieces of Sugar 1kg.",
            "effect": "After your change only 53 Pieces would be left in stock, but the draft sales hold 60 Pieces between them."
          },
          {
            "severity": "BLOCKS_SAVE",
            "documentReference": "{{saleReference->3}} (draft)",
            "description": "Draft sale holding 20 Pieces of Sugar 1kg.",
            "effect": "After your change only 53 Pieces would be left in stock, but the draft sales hold 60 Pieces between them."
          }
        ],
        "ledgerEntries": []
      }
      """
    And StockRevision table should have no records in database
    And the location product named "Sugar 1kg" should have "63" on hand

  Scenario: Seventeen pieces leave exactly the 60 the drafts hold and nothing blocks
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sugar 1kg}}",
        "userProvidedQuantityDelivered": 17,
        "unitId": "{{unitValue}}",
        "unitCost": 8.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"blocksSave": false, "blocksSaveCount": 0}
      """
    And StockRevision table should have no records in database

  Scenario: Sixteen pieces leave 59 and block the save
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sugar 1kg}}",
        "userProvidedQuantityDelivered": 16,
        "unitId": "{{unitValue}}",
        "unitCost": 8.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "blocksSave": true,
        "blocksSaveCount": 2,
        "transactions": [
          {
            "severity": "BLOCKS_SAVE",
            "effect": "After your change only 59 Pieces would be left in stock, but the draft sales hold 60 Pieces between them."
          },
          {
            "severity": "BLOCKS_SAVE",
            "effect": "After your change only 59 Pieces would be left in stock, but the draft sales hold 60 Pieces between them."
          }
        ]
      }
      """
    And StockRevision table should have no records in database

  Scenario: Discarding the second draft frees the revision down to what the first draft holds
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId->3}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Customer left"}
      """
    And the response status should be 200
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sugar 1kg}}",
        "userProvidedQuantityDelivered": 10,
        "unitId": "{{unitValue}}",
        "unitCost": 8.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"blocksSave": false, "blocksSaveCount": 0}
      """
    And StockReservation table should contain exactly these records:
      """json
      [{"saleId": "{{saleId->2}}", "storageQuantityReserved": 40}]
      """
    And StockRevision table should have no records in database
