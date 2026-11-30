@consumes-from-kafka
Feature: Discounts and surcharges on a sale
  As a cashier
  I want to give a discount or add a surcharge and see the new total
  So that the customer is billed the adjusted amount while the books show the discount separately and the cost stays the same

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the adjustment reason "Loyalty Reward" is remembered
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

  Scenario: A 10 percent order discount lowers what is owed, books the discount on its own line and leaves the cost alone
    Given I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 10.00
      }
      """
    And the response status should be 200
    And response contains details:
      """json
      {"totals": {"subtotal": 30.00, "orderLevelDiscountTotal": 3.00, "receivableTotal": 27.00, "balance": 27.00}}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "saleReference"
    And SaleAdjustment table should have exactly 1 records in database
    And the location product named "Milk" should have "9" on hand
    And the ledger entries for "{{saleReference}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | debit  | 27.00  |
      | 004.001.004     | Sales Discounts    | debit  | 3.00   |
      | 004.001.001     | Gross Sales        | credit | 30.00  |
      | 005.001.001     | Cost of Goods Sold | debit  | 12.00  |
      | 001.001.003     | Inventory          | credit | 12.00  |
    And the subledger entries for "{{saleReference}}" should be exactly:
      | contact                            | payable | receivable | running payable | running receivable |
      | {{customerReference:Mara Traders}} | 0.00    | 27.00      | 0.00            | 27.00              |
    And every parent account should equal the sum of its children
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "ADJUSTMENT_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}", "lineScoped": false}
        },
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"}
      ]
      """

  Scenario: A 5 percent rush surcharge on the line raises what is owed and counts as revenue
    Given I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "relatedSaleLineIdentity": {"transientId": "{{saleLineIdentity}}"},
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
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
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

  Scenario: Removing an adjustment before confirming puts the total back
    Given I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 10.00
      }
      """
    And I remember the response field "saleAdjustments[0].identity.transientId" as "saleAdjustmentIdentity"
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {"identity": {"transientId": "{{saleAdjustmentIdentity}}"}}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"totals": {"subtotal": 30.00, "orderLevelDiscountTotal": 0, "receivableTotal": 30.00}}
      """
    And SaleAdjustment table should have exactly 0 records in database
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And I remember the response field "referenceNumber" as "saleReference"
    And SaleAdjustment table should have exactly 0 records in database
    And the ledger entries for "{{saleReference}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | debit  | 30.00  |
      | 004.001.001     | Gross Sales        | credit | 30.00  |
      | 005.001.001     | Cost of Goods Sold | debit  | 12.00  |
      | 001.001.003     | Inventory          | credit | 12.00  |
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED"},
        {"action": "ADJUSTMENT_REMOVED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"}
      ]
      """

  Scenario: Order discounts that add up to more than the sale are refused
    Given I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 60.00
      }
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 60.00
      }
      """
    Then the response status should be 400
    And the response error should contain "Order-level discount total of KES 36.00 exceeds remaining subtotal KES 30.00"
    And Sale table should have exactly 0 records in database
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details:
      """json
      {"totals": {"subtotal": 30.00, "orderLevelDiscountTotal": 18.00, "receivableTotal": 12.00}}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "ADJUSTMENT_ADDED", "outcome": "FAILED", "saleId": null, "failureCode": "ADJ05"}
      ]
      """

  Scenario: Voiding a discounted sale reverses the discount along with everything else
    Given I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 10.00
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "saleReference"
    And the ledger group for "{{saleReference}}" should have source type "SALE"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Customer cancelled"}
      """
    Then the response status should be 200
    And the ledger entries of source type "SALE_VOID" for "{{saleReference}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | credit | 27.00  |
      | 004.001.004     | Sales Discounts    | credit | 3.00   |
      | 004.001.001     | Gross Sales        | debit  | 30.00  |
      | 001.001.003     | Inventory          | debit  | 12.00  |
      | 005.001.001     | Cost of Goods Sold | credit | 12.00  |
    And the account balances should be:
      | account         | name               | balance |
      | 001.001.003     | Inventory          | 48.00   |
      | 001.001         | Current Assets     | 48.00   |
      | 001             | Assets             | 48.00   |
      | 002.001.001     | Trade Payables     | 48.00   |
      | 002.001         | Accounts Payable   | 48.00   |
      | 002             | Liabilities        | 48.00   |
    And no other account should have a balance
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "SALE_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"reason": "Customer cancelled"}
        }
      ]
      """
