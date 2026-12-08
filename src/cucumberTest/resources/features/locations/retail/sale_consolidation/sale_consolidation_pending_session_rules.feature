@consumes-from-kafka
Feature: What a pending consolidation refuses until the combined sale exists
  As a cashier
  I want a session of lines that could not be combined to refuse what only the combined sale can take
  So that a payment, a customer change or a confirmation is never applied to the leftovers

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And a payment method named "Till" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{saleLineIdentity}}"
            },
            "quantity": 4,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"

  Scenario: A pending consolidation cannot be confirmed
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/confirm
    Then the response status should be 400
    And the response error should contain "so it cannot be saved or confirmed"
    And Sale table should contain exactly these records:
      """json
      [
        {"id": "{{saleId->0}}", "status": "DRAFT"},
        {"id": "{{saleId->1}}", "status": "DRAFT"}
      ]
      """

  Scenario: A pending consolidation takes no payment
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    Then the response status should be 400
    And the response error message should be "Payments are taken after the combined sale is generated"
    And Sale table should contain exactly these records:
      """json
      [
        {"id": "{{saleId->0}}", "status": "DRAFT"},
        {"id": "{{saleId->1}}", "status": "DRAFT"}
      ]
      """

  Scenario: A pending consolidation keeps the customer of the sales being combined
    When I PUT into /secured/sale-sessions/{{pendingSessionId}}/header with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    Then the response status should be 400
    And the response error message should be "The contact is the contact of the sales being combined"
    When I GET from /secured/sale-sessions/{{pendingSessionId}}
    Then response contains details:
      """json
      {"contactId": "{{customerId:Mara Traders}}", "contactLabel": "Mara Traders"}
      """
