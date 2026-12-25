@consumes-from-kafka
Feature: Building a purchase in a server session
  As a buyer
  I want my unsaved purchase to live on the server while I build it
  So that refreshing or reopening keeps the supplier, lines and changes

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And the location product named "Milk" is available

  Scenario: Starting and reopening a session keeps it in the unsaved list
    When I POST to /secured/purchase-sessions with payload:
      """json
      {"supplierId": "{{supplierId:Acme Dairy}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "purchaseId": null,
        "purchaseStatus": "DRAFT",
        "header": {
          "supplierId": "{{supplierId:Acme Dairy}}",
          "supplierName": "Acme Dairy"
        },
        "orderedTotal": 0,
        "lines": [],
        "uiOptions": {
          "canAddLines": true,
          "canEditLines": true,
          "canSaveDraft": true,
          "canPlaceOrder": true,
          "canCopyPurchase": false
        }
      }
      """
    And I remember the response field "id" as "purchaseSessionId"
    When I GET from /secured/purchase-sessions/{{purchaseSessionId}}
    Then the response status should be 200
    And response contains details:
      """json
      {
        "id": "{{purchaseSessionId}}",
        "purchaseStatus": "DRAFT",
        "header": {
          "supplierId": "{{supplierId:Acme Dairy}}",
          "supplierName": "Acme Dairy"
        },
        "lines": []
      }
      """
    When I GET from /secured/purchase-sessions/unsaved with query parameters:
      | mineOnly | true |
    Then the response status should be 200
    And response contains item with details:
      """json
      {
        "id": "{{purchaseSessionId}}",
        "supplierId": "{{supplierId:Acme Dairy}}",
        "supplierName": "Acme Dairy",
        "lineCount": 0,
        "orderedTotal": 0
      }
      """
    And Purchase activity table should contain exactly these records:
      """json
      [
        {
          "action": "PURCHASE_STARTED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": null
        },
        {
          "action": "PURCHASE_OPENED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": null
        }
      ]
      """

  Scenario: An abandoned session leaves the unsaved list and cannot be reopened
    Given I POST to /secured/purchase-sessions with payload:
      """json
      {"supplierId": "{{supplierId:Acme Dairy}}"}
      """
    And I remember the response field "id" as "purchaseSessionId"
    When I DELETE from /secured/purchase-sessions/unsaved/{{purchaseSessionId}}
    Then the response status should be 200
    When I GET from /secured/purchase-sessions/unsaved with query parameters:
      | mineOnly | true |
    Then the response status should be 200
    And response contains no item with details:
      """json
      {"id": "{{purchaseSessionId}}"}
      """
    When I GET from /secured/purchase-sessions/{{purchaseSessionId}}
    Then the response status should be 400
    And the response error message should be "This unsaved purchase expired or was already completed. Start a new one."
    When I GET from /secured/purchase-sessions/{{purchaseSessionId}}/activity
    Then the response status should be 200
    And response list size is 2
    And response contains item with details:
      """json
      {
        "action": "SESSION_ABANDONED",
        "outcome": "SUCCEEDED"
      }
      """
    And Purchase table should have no records in database
    And Purchase activity table should contain exactly these records:
      """json
      [
        {
          "action": "PURCHASE_STARTED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": null
        },
        {
          "action": "SESSION_ABANDONED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": null
        }
      ]
      """

  Scenario: A header edit and a line addition refresh the total, and a duplicate line is refused unchanged
    Given I POST to /secured/purchase-sessions with payload:
      """json
      {"supplierId": "{{supplierId:Acme Dairy}}"}
      """
    And I remember the response field "id" as "purchaseSessionId"
    When I PUT into /secured/purchase-sessions/{{purchaseSessionId}}/header with payload:
      """json
      {"notes": "Weekly restock"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "header": {
          "supplierId": "{{supplierId:Acme Dairy}}",
          "supplierName": "Acme Dairy",
          "notes": "Weekly restock"
        }
      }
      """
    When I PUT into /secured/purchase-sessions/{{purchaseSessionId}}/lines with payload:
      """json
      {
        "additions": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantityOrdered": 10,
            "unitId": "{{unitValue}}",
            "unitCost": 5.00
          }
        ]
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "orderedTotal": 50,
        "lines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantityOrdered": 10,
            "unitCost": 5,
            "lineTotal": 50,
            "productActive": true
          }
        ]
      }
      """
    When I PUT into /secured/purchase-sessions/{{purchaseSessionId}}/lines with payload:
      """json
      {
        "additions": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantityOrdered": 1,
            "unitId": "{{unitValue}}",
            "unitCost": 5.00
          }
        ]
      }
      """
    Then the response status should be 400
    And the response error message should be "A purchase can have only one line for each product."
    When I GET from /secured/purchase-sessions/{{purchaseSessionId}}
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "orderedTotal": 50,
        "lines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantityOrdered": 10,
            "unitCost": 5,
            "lineTotal": 50
          }
        ]
      }
      """
    And Purchase activity table should contain exactly these records:
      """json
      [
        {
          "action": "PURCHASE_STARTED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}"
        },
        {
          "action": "HEADER_UPDATED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}"
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}"
        },
        {
          "action": "LINE_UPDATED",
          "outcome": "FAILED",
          "sessionId": "{{purchaseSessionId}}",
          "failureCode": "LIN03",
          "failureMessage": "A purchase can have only one line for each product."
        },
        {
          "action": "PURCHASE_OPENED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": null
        }
      ]
      """

  Scenario: Saving a session as a draft writes the purchase and binds its activity to it
    Given I POST to /secured/purchase-sessions with payload:
      """json
      {"supplierId": "{{supplierId:Acme Dairy}}"}
      """
    And I remember the response field "id" as "purchaseSessionId"
    And I PUT into /secured/purchase-sessions/{{purchaseSessionId}}/lines with payload:
      """json
      {
        "additions": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantityOrdered": 10,
            "unitId": "{{unitValue}}",
            "unitCost": 5.00
          }
        ]
      }
      """
    And the response status should be 200
    When I POST to /secured/purchase-sessions/{{purchaseSessionId}}/draft
    Then the response status should be 200
    And I remember the response field "purchaseId" as "purchaseId"
    And I remember the response field "lines[0].identity.id" as "savedLineId"
    And response contains details:
      """json
      {
        "id": "{{purchaseSessionId}}",
        "purchaseId": "{{purchaseId}}",
        "purchaseStatus": "DRAFT",
        "orderedTotal": 50,
        "lines": [
          {
            "identity": {
              "id": "{{savedLineId}}"
            },
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantityOrdered": 10,
            "unitCost": 5,
            "lineTotal": 50
          }
        ],
        "uiOptions": {
          "canCopyPurchase": true,
          "canEditLines": true
        }
      }
      """
    When I GET from /secured/purchase-sessions/unsaved with query parameters:
      | mineOnly | true |
    Then the response status should be 200
    And response contains no item with details:
      """json
      {"id": "{{purchaseSessionId}}"}
      """
    And Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {
        "purchaseStatus": "DRAFT",
        "supplierId": "{{supplierId:Acme Dairy}}"
      }
      """
    And PurchaseLine table should contain exactly these records:
      """json
      [
        {
          "locationProductId": "{{locationProductId:Milk}}",
          "userProvidedQuantityOrdered": 10,
          "unitCost": 5
        }
      ]
      """
    And Purchase activity table should contain exactly these records:
      """json
      [
        {
          "action": "PURCHASE_STARTED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": "{{purchaseId}}"
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": "{{purchaseId}}"
        },
        {
          "action": "DRAFT_SAVED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": "{{purchaseId}}"
        }
      ]
      """
    When I GET from /secured/purchase-sessions/{{purchaseSessionId}}/activity
    Then the response status should be 200
    And response list size is 3
    And response contains item with details:
      """json
      {
        "action": "DRAFT_SAVED",
        "outcome": "SUCCEEDED",
        "createdByName": "Fake Organization User"
      }
      """
    And response contains item with details:
      """json
      {
        "action": "PURCHASE_STARTED",
        "outcome": "SUCCEEDED",
        "createdByName": "Fake Organization User"
      }
      """

  Scenario: Opening a saved draft lets its line be changed and ordered through the session
    Given a draft purchase from "{{supplierId:Acme Dairy}}" with lines:
      | product                    | quantity | unit cost |
      | {{locationProductId:Milk}} | 10       | 5.00      |
    When I POST to /secured/purchase-sessions with payload:
      """json
      {"purchaseId": "{{purchaseId}}"}
      """
    Then the response status should be 200
    And I remember the response field "id" as "purchaseSessionId"
    And response contains details:
      """json
      {
        "purchaseId": "{{purchaseId}}",
        "referenceNumber": "{{purchaseReference}}",
        "purchaseStatus": "DRAFT",
        "orderedTotal": 50,
        "lines": [
          {
            "identity": {
              "id": "{{purchaseLineId:Milk}}"
            },
            "referenceNumber": "{{purchaseLineReference:Milk}}",
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantityOrdered": 10,
            "unitCost": 5,
            "lineTotal": 50
          }
        ]
      }
      """
    When I GET from /secured/purchase-sessions/unsaved
    Then the response status should be 200
    And response contains no item with details:
      """json
      {"id": "{{purchaseSessionId}}"}
      """
    When I PUT into /secured/purchase-sessions/{{purchaseSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "id": "{{purchaseLineId:Milk}}"
            },
            "userProvidedQuantityOrdered": 12,
            "unitId": "{{unitValue}}",
            "unitCost": 5.00
          }
        ]
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "orderedTotal": 60,
        "lines": [
          {
            "identity": {
              "id": "{{purchaseLineId:Milk}}"
            },
            "userProvidedQuantityOrdered": 12,
            "unitCost": 5,
            "lineTotal": 60
          }
        ]
      }
      """
    When I POST to /secured/purchase-sessions/{{purchaseSessionId}}/order
    Then the response status should be 200
    And response contains details:
      """json
      {
        "id": "{{purchaseSessionId}}",
        "purchaseId": "{{purchaseId}}",
        "purchaseStatus": "ORDERED",
        "orderedTotal": 60,
        "lines": [
          {
            "identity": {
              "id": "{{purchaseLineId:Milk}}"
            },
            "userProvidedQuantityOrdered": 12,
            "lineTotal": 60
          }
        ],
        "uiOptions": {
          "canEditLines": false
        }
      }
      """
    And Purchase should exist in database with id {{purchaseId}} and options:
      """json
      {"purchaseStatus": "ORDERED"}
      """
    And PurchaseLine table should contain exactly these records:
      """json
      [
        {
          "locationProductId": "{{locationProductId:Milk}}",
          "userProvidedQuantityOrdered": 12,
          "unitCost": 5
        }
      ]
      """
    And Purchase activity table should contain exactly these records:
      """json
      [
        {
          "action": "PURCHASE_OPENED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": "{{purchaseId}}"
        },
        {
          "action": "LINE_UPDATED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": "{{purchaseId}}"
        },
        {
          "action": "PURCHASE_ORDERED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{purchaseSessionId}}",
          "purchaseId": "{{purchaseId}}"
        }
      ]
      """
    And StockEntry table should have no records in database
    And LedgerEntryGroup table should have no records in database
    And SubledgerEntry table should have no records in database
    When I GET from /secured/purchase-sessions/{{purchaseSessionId}}
    Then the response status should be 400
    And the response error message should be "This unsaved purchase expired or was already completed. Start a new one."
    When I GET from /secured/purchase-sessions/{{purchaseSessionId}}/activity
    Then the response status should be 200
    And response list size is 3
    And response contains item with details:
      """json
      {
        "action": "PURCHASE_ORDERED",
        "outcome": "SUCCEEDED"
      }
      """
