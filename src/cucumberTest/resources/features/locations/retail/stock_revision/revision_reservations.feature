@consumes-from-kafka
Feature: Revising a delivery line while a draft sale holds its stock
  As a manager
  I want a revision that would leave a draft sale short to be refused
  So that a saved draft never promises stock that the corrected line no longer provides

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                    | quantity | unit cost |
      | {{locationProductId:Milk}} | 10       | 5.00      |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost | line |
      | {{purchaseLineId:Milk}} | 10       | 5.00      | Milk |
    And the location product named "Milk" should have "10" on hand
    And a sale session for "{{customerId:Mara Traders}}" has "8" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft

  Scenario: A revision that would leave the draft short is refused naming the draft, and nothing is written
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 1 thing needs fixing."
    And response contains details:
      """json
      {
        "body": [
          {
            "documentReference": "{{saleReference}} (draft)",
            "description": "Draft sale holding 8 Pieces of Milk.",
            "effect": "After your change only 6 Pieces would be left in stock, but the draft sale holds 8 Pieces."
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And StockEntry table should contain exactly these records:
      """json
      [{"status": "ACTIVE", "storageBatchSize": 10, "storageQuantityRemaining": 10, "costRemaining": 50.00}]
      """
    And the location product named "Milk" should have "10" on hand
    And StockReservation table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId}}", "saleLineId": "{{saleLineId}}",
          "locationProductId": "{{locationProductId:Milk}}", "storageQuantityReserved": 8
        }
      ]
      """

  Scenario: A revision that still leaves enough for the draft is saved
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 8,
        "unitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 200
    And the location product named "Milk" should have "8" on hand
    And StockRevision table should have exactly 1 records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId}}", "saleLineId": "{{saleLineId}}",
          "locationProductId": "{{locationProductId:Milk}}", "storageQuantityReserved": 8
        }
      ]
      """
    And StockEntry table should contain exactly these records:
      """json
      [
        {"status": "REPLACED", "storageBatchSize": 10, "storageQuantityRemaining": 0, "costRemaining": 0.00},
        {
          "status": "ACTIVE", "storageBatchSize": 8, "storageQuantityRemaining": 8,
          "batchCost": 40.00, "costRemaining": 40.00
        }
      ]
      """
