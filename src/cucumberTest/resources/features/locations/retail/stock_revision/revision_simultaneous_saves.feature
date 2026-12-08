@consumes-from-kafka
Feature: Two people saving the same revision at the same moment
  As a manager
  I want exactly one of two simultaneous saves of a delivery line to be written
  So that the stock, the cost and what we owe change once, and the other person is told the line was already changed

  # One layer: 10 at 5.00. Both people save 7 at 5.00 at the same time.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And the location product named "Milk" is available
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                    | quantity | unit cost |
      | {{locationProductId:Milk}} | 10       | 5.00      |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost | line |
      | {{purchaseLineId:Milk}} | 10       | 5.00      | Milk |
    And the location product named "Milk" should have "10" on hand

  Scenario: One save is written and the other is refused as already changed
    When I POST to /secured/deliveries/line-revisions twice at the same time with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 7,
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
            "documentReference": "{{deliveryLineReference:Milk}}",
            "description": "This delivery line has already been changed.",
            "effect": "Change its latest line instead."
          }
        ]
      }
      """
    And StockRevision table should have exactly 1 records in database
    And the ledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 15.00  |
      | 001.001.003 | Inventory      | credit | 15.00  |
    And StockEntry table should contain exactly these records:
      """json
      [
        {"status": "REPLACED", "storageBatchSize": 10, "storageQuantityRemaining": 0, "costRemaining": 0.00},
        {"status": "ACTIVE", "storageBatchSize": 7, "storageQuantityRemaining": 7, "costRemaining": 35.00}
      ]
      """
    And the location product named "Milk" should have "7" on hand
