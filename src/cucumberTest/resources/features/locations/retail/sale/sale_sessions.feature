@consumes-from-kafka
Feature: Building a sale in a session
  As a cashier
  I want to open a sale session, add and change lines and see what is in stock
  So that I know the total and whether the goods are there before I confirm anything

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And the location product named "Milk" should have "12" on hand

  Scenario: Starting a session for a customer opens an empty draft with no total
    When I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "contactId": "{{customerId:Mara Traders}}",
        "contactLabel": "Mara Traders",
        "walkInCustomer": false,
        "saleStatus": "DRAFT",
        "totals": {"subtotal": 0, "receivableTotal": 0, "balance": 0}
      }
      """
    When I remember the response field "id" as "saleSessionId"
    And I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details:
      """json
      {"id": "{{saleSessionId}}", "contactLabel": "Mara Traders", "saleStatus": "DRAFT"}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": null}
      ]
      """

  Scenario: Adding a line prices it from the product and shows what is in stock
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleLines": [
          {
            "productLabel": "{{locationProductReference:Milk}} - Dairy - Milk",
            "quantity": 3,
            "unitPrice": 10.00,
            "lineTotal": 30.00,
            "quantityOnHand": 12,
            "quantityReserved": 0,
            "quantityAvailable": 12
          }
        ],
        "totals": {"subtotal": 30.00, "receivableTotal": 30.00, "balance": 30.00}
      }
      """
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details:
      """json
      {"saleLines": [{"quantity": 3, "lineTotal": 30.00}], "totals": {"subtotal": 30.00}}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "quantity": "3 Pieces"}
        }
      ]
      """

  Scenario: A product without a default sale price cannot be added as a line
    Given a product named "Butter" exists
    And the location product named "Butter" is available
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Butter}}", "quantity": 1}]}
      """
    Then the response status should be 400
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details:
      """json
      {"saleLines": [], "totals": {"subtotal": 0}}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": null},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "FAILED",
          "sessionId": "{{saleSessionId}}",
          "failureCode": "LIN08",
          "failureMessage": "Product {{locationProductReference:Butter}} - Dairy - Butter has no default sale price"
        }
      ]
      """

  Scenario: Changing a line quantity reprices it and removing the line empties the sale
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": 5, "unitId": "{{unitValue}}"}
        ]
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleLines": [{"quantity": 5, "unitPrice": 10.00, "lineTotal": 50.00}],
        "totals": {"subtotal": 50.00, "receivableTotal": 50.00, "balance": 50.00}
      }
      """
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"removals": [{"transientId": "{{saleLineIdentity}}"}]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"totals": {"subtotal": 0, "receivableTotal": 0, "balance": 0}}
      """
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details:
      """json
      {"saleLines": [], "totals": {"subtotal": 0}}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "before": "3 Pieces", "after": "5 Pieces"}
        },
        {
          "action": "LINE_REMOVED",
          "outcome": "SUCCEEDED",
          "details": {"product": "{{locationProductReference:Milk}} - Milk"}
        }
      ]
      """

  Scenario: A saved line edited and removed in one request is only removed, releasing its own stock hold
    Given a product named "Tea" exists
    And the location product named "Tea" is available
    And the location product "{{locationProductId:Tea}}" is priced at "40.00"
    And stock of "{{locationProductId:Tea}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 10       | 15.00     |
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "additions": [
          {"locationProductId": "{{locationProductId:Milk}}", "quantity": 3},
          {"locationProductId": "{{locationProductId:Tea}}", "quantity": 2}
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "saleLines.find { it.quantity == 3 }.identity.id" as "firstLine"
    And I remember the response field "saleLines.find { it.quantity == 2 }.identity.id" as "secondLine"
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId}}", "saleLineId": "{{firstLine}}", "storageQuantityReserved": 3},
        {"saleId": "{{saleId}}", "saleLineId": "{{secondLine}}", "storageQuantityReserved": 2}
      ]
      """
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {"identity": {"id": "{{firstLine}}"}, "quantity": 4, "unitId": "{{unitValue}}"},
          {"identity": {"id": "{{secondLine}}"}, "quantity": 5, "unitId": "{{unitValue}}"}
        ],
        "removals": [{"id": "{{secondLine}}"}]
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [{"identity": {"id": "{{firstLine}}"}, "quantity": 4, "lineTotal": 40.00}],
        "totals": {"subtotal": 40.00, "receivableTotal": 40.00}
      }
      """
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId}}", "saleLineId": "{{firstLine}}", "storageQuantityReserved": 3}
      ]
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "before": "3 Pieces", "after": "4 Pieces"}
        },
        {
          "action": "LINE_REMOVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"product": "{{locationProductReference:Tea}} - Tea"}
        }
      ]
      """

  Scenario: An abandoned session disappears from the open sessions
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I GET from /secured/sale-sessions/unsaved
    Then response contains item with details:
      """json
      {"id": "{{saleSessionId}}", "contactLabel": "Mara Traders"}
      """
    When I DELETE to /secured/sale-sessions/unsaved/{{saleSessionId}}
    Then the response status should be 200
    When I GET from /secured/sale-sessions/unsaved
    Then response contains no item with details:
      """json
      {"id": "{{saleSessionId}}"}
      """
    And Sale table should have exactly 0 records in database
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": null},
        {"action": "SESSION_ABANDONED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": null}
      ]
      """
