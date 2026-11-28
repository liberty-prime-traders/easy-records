@consumes-from-kafka
Feature: The payments report
  As a manager
  I want one list of what customers paid us and what we paid suppliers, with voided ones marked
  So that I can see money in and out by method and check it against the till

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And a payment method named "Till" exists
    And a payment method named "Card" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And the location product named "Milk" should have "12" on hand
    And a payment of "30.00" is made on the purchase with "{{paymentMethodId:Till}}"
    And a payment of "18.00" is made on the purchase with "{{paymentMethodId:Till}}"
    And I POST to /secured/supplier-payments/void with payload:
      """json
      {"supplierPaymentId": "{{supplierPaymentId}}", "reason": "Entered twice"}
      """
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session has a payment of "40.00" with "{{paymentMethodId:Till}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "2" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Card}}", "amount": 20.00}
      """
    And I remember the response field "salePayments[0].identity.id" as "salePaymentId"
    And I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong card"}
      """

  Scenario: Sale and supplier payments are listed together, newest first, with direction and voided state
    When I POST to /secured/payments/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {"recordedFrom": "{{dayAgo}}", "recordedBefore": "{{dayAhead}}"}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "contents": [
          {
            "type": "SALE",
            "parentReferenceNumber": "{{saleReference->1}}",
            "contactName": "Mara Traders",
            "paymentMethodName": "Card",
            "amount": 20.00,
            "balanceEffect": "ADDS",
            "voided": true,
            "voidedReason": "Wrong card"
          },
          {
            "type": "SALE",
            "parentReferenceNumber": "{{saleReference->0}}",
            "paymentMethodName": "Till",
            "amount": 40.00,
            "balanceEffect": "ADDS",
            "voided": false
          },
          {
            "type": "PURCHASE",
            "parentReferenceNumber": "{{purchaseReference}}",
            "contactName": "Acme Dairy",
            "paymentMethodName": "Till",
            "amount": 18.00,
            "balanceEffect": "SUBTRACTS",
            "voided": true,
            "voidedReason": "Entered twice"
          },
          {
            "type": "PURCHASE",
            "paymentMethodName": "Till",
            "amount": 30.00,
            "balanceEffect": "SUBTRACTS",
            "voided": false
          }
        ]
      }
      """

  Scenario Outline: The list can be narrowed by type, voided state, method, amount and reference
    When I POST to /secured/payments/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {"recordedFrom": "{{dayAgo}}", "recordedBefore": "{{dayAhead}}", <filter>}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {"contents": <payments>}
      """

    Examples:
      | filter                                              | payments                                   |
      | "types": ["PURCHASE"]                               | [{"amount": 18.00}, {"amount": 30.00}]     |
      | "statuses": ["VOIDED"]                              | [{"amount": 20.00}, {"amount": 18.00}]     |
      | "statuses": ["ACTIVE"]                              | [{"amount": 40.00}, {"amount": 30.00}]     |
      | "paymentMethodIds": ["{{paymentMethodId:Card}}"]    | [{"amount": 20.00}]                        |
      | "minAmount": 35                                     | [{"amount": 40.00}]                        |
      | "maxAmount": 19                                     | [{"amount": 18.00}]                        |
      | "referenceNumbersByType": {"SALE": ["{{saleReference->0}}"]} | [{"amount": 40.00}]                |

  Scenario: The summary totals each type separately by method and agrees with the till
    When I POST to /secured/payments/summary with payload:
      """json
      {"recordedFrom": "{{dayAgo}}", "recordedBefore": "{{dayAhead}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "summaries": [
          {
            "type": "SALE",
            "balanceEffect": "ADDS",
            "activeTotal": 40.00,
            "voidedTotal": 20.00,
            "activeCount": 1,
            "voidedCount": 1,
            "methods": [
              {"paymentMethodName": "Card", "activeTotal": 0, "voidedTotal": 20.00},
              {"paymentMethodName": "Till", "activeTotal": 40.00, "voidedTotal": 0}
            ]
          },
          {
            "type": "PURCHASE",
            "balanceEffect": "SUBTRACTS",
            "activeTotal": 30.00,
            "voidedTotal": 18.00,
            "activeCount": 1,
            "voidedCount": 1,
            "methods": [{"paymentMethodName": "Till", "activeTotal": 30.00, "voidedTotal": 18.00}]
          }
        ]
      }
      """
    And the account balances should be:
      | account     | name | balance |
      | 001.001.001 | Cash | 10.00   |
