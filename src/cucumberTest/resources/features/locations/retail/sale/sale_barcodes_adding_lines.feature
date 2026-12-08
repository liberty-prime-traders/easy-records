@consumes-from-kafka
Feature: Scanning barcodes onto a sale adds lines and quantities
  As a cashier
  I want a scanned barcode to add its product to the sale, or one more of it
  So that I can ring up items without searching for them

  Background:
    Given the organization user "org-user@test.local" has the organization role "MANAGE_PRODUCT_BARCODES"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" with the barcode "4006381333931" exists
    And a product named "Tea" with the barcode "036000291452" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product named "Tea" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And the location product "{{locationProductId:Tea}}" is priced at "40.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And stock of "{{locationProductId:Tea}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 10       | 15.00     |
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"

  Scenario: Scanning a product not on the sale adds it as a line of one, and scanning it again makes two
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": [" 4006381333931 "]}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1, "lineTotal": 10.00}],
        "totals": {"subtotal": 10.00}
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 1,
            "lineTotal": 10.00
          }
        ]
      }
      """
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333931"]}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 2, "lineTotal": 20.00}],
        "totals": {"subtotal": 20.00}
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 2,
            "lineTotal": 20.00
          }
        ],
        "totals": {
          "subtotal": 20.00
        }
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "after": "2 Pieces"}
        }
      ]
      """

  Scenario: Scans held and sent together add up, a repeated barcode counting once per scan
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333931", "036000291452", " 4006381333931 "]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleLines": [
          {"locationProductId": "{{locationProductId:Milk}}", "quantity": 2},
          {"locationProductId": "{{locationProductId:Tea}}", "quantity": 1}
        ]
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 2,
            "lineTotal": 20.00
          },
          {
            "locationProductId": "{{locationProductId:Tea}}",
            "userProvidedQuantity": 1,
            "lineTotal": 40.00
          }
        ]
      }
      """

  Scenario: A scan sent with pending edits applies them all, and adds its one to the edit of its own line
    Given I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Tea}}", "quantity": 1}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "teaLine"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}],
        "updates": [{"identity": {"transientId": "{{teaLine}}"}, "quantity": 3, "unitId": "{{unitValue}}"}],
        "barcodesToAddOrIncrement": ["036000291452"]
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [
          {"locationProductId": "{{locationProductId:Milk}}", "quantity": 4, "lineTotal": 40.00},
          {"locationProductId": "{{locationProductId:Tea}}", "quantity": 4, "lineTotal": 160.00}
        ],
        "totals": {"subtotal": 200.00}
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 4,
            "lineTotal": 40.00
          },
          {
            "locationProductId": "{{locationProductId:Tea}}",
            "userProvidedQuantity": 4,
            "lineTotal": 160.00
          }
        ],
        "totals": {
          "subtotal": 200.00
        }
      }
      """

  Scenario: Scanning beside an addition of the same product adds its one to that addition
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "additions": [{"locationProductId": "{{locationProductId:Tea}}", "quantity": 2}],
        "barcodesToAddOrIncrement": ["036000291452"]
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {"saleLines": [{"locationProductId": "{{locationProductId:Tea}}", "quantity": 3, "lineTotal": 120.00}]}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Tea}}",
            "userProvidedQuantity": 3,
            "lineTotal": 120.00
          }
        ]
      }
      """

  Scenario: Scanning a product whose line is removed in the same request leaves one fresh line of it
    Given I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "milkLine"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"removals": [{"transientId": "{{milkLine}}"}], "barcodesToAddOrIncrement": ["4006381333931"]}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {"saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1, "lineTotal": 10.00}]}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 1,
            "lineTotal": 10.00
          }
        ]
      }
      """

  Scenario: A scan batch sent again after its answer was lost adds its products once
    Given I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333931"], "scanBatchId": "5d7c9e2a-41b6-4f0e-9a3d-2c8e61f04b17"}
      """
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333931"], "scanBatchId": "5d7c9e2a-41b6-4f0e-9a3d-2c8e61f04b17"}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {"saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1}]}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"}
      ]
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "lastProcessedScanBatchId": "5d7c9e2a-41b6-4f0e-9a3d-2c8e61f04b17",
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 1
          }
        ]
      }
      """
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333931"], "scanBatchId": "a3f08b6d-9c21-4e57-8b0f-6d14e9c2a7b5"}
      """
    Then response contains details with exact lists:
      """json
      {"saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 2}]}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "lastProcessedScanBatchId": "a3f08b6d-9c21-4e57-8b0f-6d14e9c2a7b5",
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 2
          }
        ]
      }
      """
