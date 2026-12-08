@consumes-from-kafka
Feature: Surcharges on a sale
  As a cashier
  I want to add a surcharge to a line and see the new total
  So that the customer is billed the surcharged amount and the surcharge counts as revenue

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the adjustment reason "Rush / Priority Processing" is remembered
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And the location product named "Milk" should have "12" on hand
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"

  Scenario: A 5 percent rush surcharge on the line raises what is owed and counts as revenue
    Given I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "relatedSaleLineIdentity": {
              "transientId": "{{saleLineIdentity}}"
            },
        "adjustmentReasonId": "{{adjustmentReasonId:Rush / Priority Processing}}",
        "direction": "SURCHARGE",
        "percentage": 5.00
      }
      """
    And the response status should be 200
    And response contains details:
      """json
      {"totals": {"subtotal": 30.00, "lineLevelSurchargeTotal": 1.50, "receivableTotal": 31.50}}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleAdjustments": [
          {
            "adjustmentReasonId": "{{adjustmentReasonId:Rush / Priority Processing}}",
            "direction": "SURCHARGE",
            "calculationMethod": "PERCENTAGE",
            "value": 5.00,
            "relatedSaleLineIdentity": {
              "transientId": "{{saleLineIdentity}}"
            }
          }
        ],
        "totals": {
          "lineLevelSurchargeTotal": 1.50,
          "receivableTotal": 31.50
        }
      }
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And the Redis sale session {{saleSessionId}} is not stored
    And I remember the response field "referenceNumber" as "saleReference"
    And the ledger entries for "{{saleReference}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | debit  | 31.50  |
      | 004.001.001     | Gross Sales        | credit | 31.50  |
      | 005.001.001     | Cost of Goods Sold | debit  | 12.00  |
      | 001.001.003     | Inventory          | credit | 12.00  |
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {
          "action": "ADJUSTMENT_ADDED",
          "outcome": "SUCCEEDED",
          "details": {"adjustmentReasonId": "{{adjustmentReasonId:Rush / Priority Processing}}", "lineScoped": true}
        },
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"}
      ]
      """

