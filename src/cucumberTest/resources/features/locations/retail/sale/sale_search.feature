@consumes-from-kafka
Feature: Finding sales
  As a manager
  I want to search sales by status, customer, payment and amount and see their totals
  So that I can follow what was sold, what is still owed and what was voided

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And a sale customer named "Zed Stores" exists
    And a payment method named "Till" exists
    And the adjustment reason "Loyalty Reward" is remembered
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And the location product named "Milk" should have "12" on hand
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session has a payment of "30.00" with "{{paymentMethodId:Till}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "2" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Zed Stores}}" has "3" of "{{locationProductId:Milk}}"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 10.00
      }
      """
    And the sale session is confirmed
    And a sale session for "{{customerId:Zed Stores}}" has "1" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And a sale session for "{{customerId:Mara Traders}}" has "1" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And the sale is voided with reason "Customer cancelled"
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "PAYMENT_ADDED", "outcome": "SUCCEEDED", "details": {"paymentMethod": "Till", "amount": "KES 30.00"}},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED"},
        {"action": "SALE_VOIDED", "outcome": "SUCCEEDED", "details": {"reason": "Customer cancelled"}}
      ]
      """

  Scenario Outline: Sales are found by status, payment, amount, discount and reference
    When I POST to /secured/sales/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {"createdFrom": "{{dayAgo}}", "createdBefore": "{{dayAhead}}", <filter>}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {"contents": <sales>}
      """

    Examples:
      | filter                                              | sales                                         |
      | "saleStatuses": ["DRAFT"]                           | [{"referenceNumber": "{{saleReference->3}}"}] |
      | "saleStatuses": ["VOIDED"]                          | [{"referenceNumber": "{{saleReference->4}}"}] |
      | "saleStatuses": ["CONFIRMED"], "maxReceivableTotal": 20 | [{"referenceNumber": "{{saleReference->1}}"}] |
      | "paymentStatuses": ["FULLY_SETTLED"]                | [{"referenceNumber": "{{saleReference->0}}"}] |
      | "minReceivableTotal": 28, "maxReceivableTotal": 30  | [{"referenceNumber": "{{saleReference->0}}"}] |
      | "minDiscountTotal": 1                               | [{"referenceNumber": "{{saleReference->2}}"}] |
      | "saleReferenceNumbers": ["{{saleReference->1}}"]    | [{"referenceNumber": "{{saleReference->1}}"}] |

  Scenario: Searching by customer lists that customer's sales and no one else's
    When I POST to /secured/sales/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {
          "createdFrom": "{{dayAgo}}",
          "createdBefore": "{{dayAhead}}",
          "contactIds": ["{{customerId:Zed Stores}}"]
        }
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {"contents": [{"referenceNumber": "{{saleReference->2}}"}, {"referenceNumber": "{{saleReference->3}}"}]}
      """

  Scenario: Each sale shows who bought it, its status, what was paid and what is still owed
    When I POST to /secured/sales/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {
          "createdFrom": "{{dayAgo}}",
          "createdBefore": "{{dayAhead}}",
          "saleReferenceNumbers": ["{{saleReference->0}}", "{{saleReference->2}}"]
        }
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "contents": [
          {
            "referenceNumber": "{{saleReference->0}}",
            "contactName": "Mara Traders",
            "status": "CONFIRMED",
            "paymentStatus": "FULLY_SETTLED",
            "totalPaid": 30.00,
            "arrearsTotal": 0
          },
          {
            "referenceNumber": "{{saleReference->2}}",
            "contactName": "Zed Stores",
            "status": "CONFIRMED",
            "paymentStatus": "UNPAID",
            "totalPaid": 0,
            "arrearsTotal": 27.00
          }
        ]
      }
      """

  Scenario: Pages run newest first and the cursor carries on where the last page ended
    When I POST to /secured/sales/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 2,
        "parameters": {"createdFrom": "{{dayAgo}}", "createdBefore": "{{dayAhead}}"}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "hasMore": true,
        "contents": [{"referenceNumber": "{{saleReference->4}}"}, {"referenceNumber": "{{saleReference->3}}"}]
      }
      """
    And I remember the response field "currentCursor" as "searchCursor"
    When I POST to /secured/sales/search with payload:
      """json
      {
        "previousCursor": "{{searchCursor}}",
        "requestedSize": 2,
        "parameters": {"createdFrom": "{{dayAgo}}", "createdBefore": "{{dayAhead}}"}
      }
      """
    Then response contains details with exact lists in order:
      """json
      {
        "hasMore": true,
        "contents": [{"referenceNumber": "{{saleReference->2}}"}, {"referenceNumber": "{{saleReference->1}}"}]
      }
      """
    And I remember the response field "currentCursor" as "searchCursor"
    When I POST to /secured/sales/search with payload:
      """json
      {
        "previousCursor": "{{searchCursor}}",
        "requestedSize": 2,
        "parameters": {"createdFrom": "{{dayAgo}}", "createdBefore": "{{dayAhead}}"}
      }
      """
    Then response contains details with exact lists in order:
      """json
      {"hasMore": false, "contents": [{"referenceNumber": "{{saleReference->0}}"}]}
      """

  Scenario: The summary adds up the same sales the search lists
    When I POST to /secured/sales/search/summary with payload:
      """json
      {"createdFrom": "{{dayAgo}}", "createdBefore": "{{dayAhead}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "statuses": [
          {
            "status": "CONFIRMED",
            "saleCount": 3,
            "receivableTotal": 77.00,
            "discountTotal": 3.00,
            "paidTotal": 30.00
          },
          {"status": "DRAFT", "saleCount": 1},
          {"status": "VOIDED", "saleCount": 1}
        ],
        "confirmedReceivableTotal": 77.00,
        "confirmedDiscountTotal": 3.00,
        "paidTotal": 30.00
      }
      """
