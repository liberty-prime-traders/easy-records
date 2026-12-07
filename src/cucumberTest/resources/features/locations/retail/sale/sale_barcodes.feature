@consumes-from-kafka
Feature: Scanning barcodes onto a sale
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
      {"barcodeToAddOrIncrement": " 4006381333931 "}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1, "lineTotal": 10.00}],
        "totals": {"subtotal": 10.00}
      }
      """
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodeToAddOrIncrement": "4006381333931"}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 2, "lineTotal": 20.00}],
        "totals": {"subtotal": 20.00}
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
        "barcodeToAddOrIncrement": "036000291452"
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

  Scenario: Scanning beside an addition of the same product adds its one to that addition
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "additions": [{"locationProductId": "{{locationProductId:Tea}}", "quantity": 2}],
        "barcodeToAddOrIncrement": "036000291452"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {"saleLines": [{"locationProductId": "{{locationProductId:Tea}}", "quantity": 3, "lineTotal": 120.00}]}
      """

  Scenario: Scanning a product whose line is removed in the same request leaves one fresh line of it
    Given I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "milkLine"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"removals": [{"transientId": "{{milkLine}}"}], "barcodeToAddOrIncrement": "4006381333931"}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {"saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1, "lineTotal": 10.00}]}
      """

  Scenario: An unregistered barcode is refused with the barcode in the body, and nothing else in the request applies
    Given I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "milkLine"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [{"identity": {"transientId": "{{milkLine}}"}, "quantity": 6, "unitId": "{{unitValue}}"}],
        "barcodeToAddOrIncrement": "5901234123457"
      }
      """
    Then the response status should be 400
    And the response error message should be "Barcode 5901234123457 is not registered to any product"
    And response contains details:
      """json
      {"body": {"unregisteredBarcodeValue": "5901234123457", "canRegisterBarcode": true}}
      """
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details with exact lists:
      """json
      {"saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1}]}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {
          "action": "LINE_ADDED",
          "outcome": "FAILED",
          "failureCode": "LIN11",
          "failureMessage": "Barcode 5901234123457 is not registered to any product"
        }
      ]
      """

  Scenario: A barcode with a wrong check digit is refused and adds nothing
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodeToAddOrIncrement": "4006381333932"}
      """
    Then the response status should be 400
    And the response error message should be "Barcode check digit is invalid"
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details with exact lists:
      """json
      {"saleLines": []}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {
          "action": "LINE_ADDED",
          "outcome": "FAILED",
          "failureCode": "LIN10",
          "failureMessage": "Barcode check digit is invalid"
        }
      ]
      """

  Scenario: A barcode of a product this location no longer sells is refused
    Given the location product "{{locationProductId:Tea}}" is deactivated
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodeToAddOrIncrement": "036000291452"}
      """
    Then the response status should be 400
    And the response error message should be "The product with barcode 036000291452 is not sold at this location"
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details with exact lists:
      """json
      {"saleLines": []}
      """

  Scenario: An expired barcode no longer finds its product
    Given the barcode "{{productBarcode:4006381333931}}" has been expired
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodeToAddOrIncrement": "4006381333931"}
      """
    Then the response status should be 400
    And the response error message should be "Barcode 4006381333931 is not registered to any product"
    And response contains details:
      """json
      {"body": {"unregisteredBarcodeValue": "4006381333931", "canRegisterBarcode": true}}
      """
