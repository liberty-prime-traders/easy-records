@consumes-from-kafka
Feature: Scanning barcodes onto a sale refuses the barcodes that cannot be sold
  As a cashier
  I want a barcode that cannot be sold to be refused beside the sale
  So that the rest of the scans in the same request still go through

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

  Scenario: An unregistered barcode is refused beside the session, and the rest of the request applies
    Given I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "milkLine"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [{"identity": {"transientId": "{{milkLine}}"}, "quantity": 6, "unitId": "{{unitValue}}"}],
        "barcodesToAddOrIncrement": ["5901234123457"]
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 6}],
        "refusedBarcodes": [
          {
            "barcodeValue": "5901234123457",
            "refusalMessage": "Barcode 5901234123457 is not registered to any product",
            "canRegisterBarcode": true
          }
        ]
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 6,
            "lineTotal": 60.00
          }
        ]
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED"},
        {
          "action": "LINE_ADDED",
          "outcome": "FAILED",
          "failureCode": "LIN11",
          "failureMessage": "Barcode 5901234123457 is not registered to any product"
        }
      ]
      """

  Scenario: A batch adds its good scans and refuses each bad barcode once, in scan order
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333931", "5901234123457", "4006381333932", " 5901234123457 "]}
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1}],
        "refusedBarcodes": [
          {
            "barcodeValue": "5901234123457",
            "refusalMessage": "Barcode 5901234123457 is not registered to any product",
            "canRegisterBarcode": true
          },
          {
            "barcodeValue": "4006381333932",
            "refusalMessage": "Barcode check digit is invalid",
            "canRegisterBarcode": false
          }
        ]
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
        },
        {
          "action": "LINE_ADDED",
          "outcome": "FAILED",
          "failureCode": "LIN10",
          "failureMessage": "Barcode check digit is invalid"
        }
      ]
      """

  Scenario: Refusals answer only the request that carried them
    Given I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["5901234123457"]}
      """
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333931"]}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1}],
        "refusedBarcodes": []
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

  Scenario: A barcode with a wrong check digit is refused and adds nothing
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333932"]}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [],
        "refusedBarcodes": [
          {
            "barcodeValue": "4006381333932",
            "refusalMessage": "Barcode check digit is invalid",
            "canRegisterBarcode": false
          }
        ]
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": []
      }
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
      {"barcodesToAddOrIncrement": ["036000291452"]}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [],
        "refusedBarcodes": [
          {
            "barcodeValue": "036000291452",
            "refusalMessage": "The product with barcode 036000291452 is not sold at this location",
            "canRegisterBarcode": false
          }
        ]
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": []
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {
          "action": "LINE_ADDED",
          "outcome": "FAILED",
          "failureCode": "LIN12",
          "failureMessage": "The product with barcode 036000291452 is not sold at this location"
        }
      ]
      """

  Scenario: An expired barcode no longer finds its product
    Given the barcode "{{productBarcode:4006381333931}}" has been expired
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333931"]}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "saleLines": [],
        "refusedBarcodes": [
          {
            "barcodeValue": "4006381333931",
            "refusalMessage": "Barcode 4006381333931 is not registered to any product",
            "canRegisterBarcode": true
          }
        ]
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": []
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {
          "action": "LINE_ADDED",
          "outcome": "FAILED",
          "failureCode": "LIN11",
          "failureMessage": "Barcode 4006381333931 is not registered to any product"
        }
      ]
      """
