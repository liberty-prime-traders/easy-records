Feature: Registering barcodes while creating a product
  As an organization user who manages product barcodes
  I want to give a new product its barcodes in the same step that creates it
  So that a product is never left half-registered and no barcode ends up on two products

  Background:
    Given I am authenticated as a platform admin
    And the organization user "platform-admin@test.local" has the organization role "MANAGE_PRODUCT_BARCODES"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected

  Scenario: Creating a product with two barcodes stores the product and both active barcodes
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["4006381333931", "036000291452"]
      }
      """
    Then the response status should be 200
    And I remember the response field "id" as "wholeMilk"
    And response contains details with exact lists:
      """json
      {
        "productName": "Whole Milk",
        "productGroupName": "Dairy",
        "baseUnit": "Piece",
        "status": "ACTIVE",
        "persistedBarcodes": [
          {"orgProductId": "{{wholeMilk}}", "barcodeValue": "4006381333931", "barcodeType": "EAN_13"},
          {"orgProductId": "{{wholeMilk}}", "barcodeValue": "036000291452", "barcodeType": "UPC_A"}
        ]
      }
      """
    And Organization_Product should exist in database with id {{wholeMilk}} and options:
      """json
      {"productName": "Whole Milk", "productGroupId": "{{productGroup}}", "status": "ACTIVE"}
      """
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"orgProductId": "{{wholeMilk}}", "barcodeValue": "4006381333931", "barcodeType": "EAN_13", "endOn": null},
        {"orgProductId": "{{wholeMilk}}", "barcodeValue": "036000291452", "barcodeType": "UPC_A", "endOn": null}
      ]
      """
    When I GET from /secured/product-barcodes?orgProductId={{wholeMilk}}
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      [
        {"orgProductId": "{{wholeMilk}}", "barcodeValue": "4006381333931", "barcodeType": "EAN_13"},
        {"orgProductId": "{{wholeMilk}}", "barcodeValue": "036000291452", "barcodeType": "UPC_A"}
      ]
      """

  Scenario Outline: A <barcodeType> barcode is stored with the type its length names
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["<barcodeValue>"]
      }
      """
    Then the response status should be 200
    And I remember the response field "id" as "wholeMilk"
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"orgProductId": "{{wholeMilk}}", "barcodeValue": "<barcodeValue>", "barcodeType": "<barcodeType>"}
      ]
      """

    Examples:
      | barcodeValue   | barcodeType |
      | 96385074       | EAN_8       |
      | 036000291452   | UPC_A       |
      | 4006381333931  | EAN_13      |
      | 10012345678902 | GTIN_14     |

  Scenario: A product that groups several brands holds each brand's barcode of the same type
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Lotion",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["042100005264", "078742354866", "030500562111"]
      }
      """
    Then the response status should be 200
    And I remember the response field "id" as "lotion"
    And response contains details with exact lists:
      """json
      {
        "productName": "Lotion",
        "persistedBarcodes": [
          {"orgProductId": "{{lotion}}", "barcodeValue": "042100005264", "barcodeType": "UPC_A"},
          {"orgProductId": "{{lotion}}", "barcodeValue": "078742354866", "barcodeType": "UPC_A"},
          {"orgProductId": "{{lotion}}", "barcodeValue": "030500562111", "barcodeType": "UPC_A"}
        ]
      }
      """
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"orgProductId": "{{lotion}}", "barcodeValue": "042100005264", "barcodeType": "UPC_A", "endOn": null},
        {"orgProductId": "{{lotion}}", "barcodeValue": "078742354866", "barcodeType": "UPC_A", "endOn": null},
        {"orgProductId": "{{lotion}}", "barcodeValue": "030500562111", "barcodeType": "UPC_A", "endOn": null}
      ]
      """
    When I GET from /secured/product-barcodes?orgProductId={{lotion}}
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      [
        {"orgProductId": "{{lotion}}", "barcodeValue": "042100005264", "barcodeType": "UPC_A"},
        {"orgProductId": "{{lotion}}", "barcodeValue": "078742354866", "barcodeType": "UPC_A"},
        {"orgProductId": "{{lotion}}", "barcodeValue": "030500562111", "barcodeType": "UPC_A"}
      ]
      """

  Scenario: Spaces a scanner leaves around a barcode are trimmed before it is stored
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["  4006381333931 "]
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"persistedBarcodes": [{"barcodeValue": "4006381333931"}]}
      """
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"barcodeValue": "4006381333931", "barcodeType": "EAN_13"}
      ]
      """

  Scenario: The same barcode listed twice is registered once
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["4006381333931", "4006381333931"]
      }
      """
    Then the response status should be 200
    And I remember the response field "id" as "wholeMilk"
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"orgProductId": "{{wholeMilk}}", "barcodeValue": "4006381333931"}
      ]
      """

  Scenario: Two entries that trim to the same barcode are refused and nothing is saved
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["4006381333931", " 4006381333931"]
      }
      """
    Then the response status should be 400
    And the response error message should be "The same barcode was entered more than once"
    And Organization_Product table should have no records in database
    And Product_Barcode table should have no records in database

  Scenario: One barcode with a wrong check digit rolls back the product and its valid barcodes
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["036000291452", "4006381333932"]
      }
      """
    Then the response status should be 400
    And the response error message should be "Barcode check digit is invalid"
    And Organization_Product table should have no records in database
    And Product_Barcode table should have no records in database

  Scenario: Barcodes active on other products are refused, each listed with its owner in the order entered
    Given a product named "Skim Milk" with the barcode "4006381333931" exists
    And a product named "Oat Milk" with the barcode "036000291452" exists
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["5901234123457", "036000291452", "4006381333931"]
      }
      """
    Then the response status should be 400
    And the response error message should be "2 barcodes are already used by other products."
    And response contains details with exact lists in order:
      """json
      {
        "body": [
          {
            "barcodeValue": "036000291452",
            "owningProductId": "{{product:Oat Milk}}",
            "owningProductName": "Oat Milk",
            "owningProductReference": "{{productReference:Oat Milk}}"
          },
          {
            "barcodeValue": "4006381333931",
            "owningProductId": "{{product:Skim Milk}}",
            "owningProductName": "Skim Milk",
            "owningProductReference": "{{productReference:Skim Milk}}"
          }
        ]
      }
      """
    And Organization_Product table should contain exactly these records:
      """json
      [
        {"productName": "Skim Milk"},
        {"productName": "Oat Milk"}
      ]
      """
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"orgProductId": "{{product:Skim Milk}}", "barcodeValue": "4006381333931", "endOn": null},
        {"orgProductId": "{{product:Oat Milk}}", "barcodeValue": "036000291452", "endOn": null}
      ]
      """

  Scenario: An expired barcode can be registered on a new product and its old row stays expired
    Given a product named "Skim Milk" with the barcode "4006381333931" exists
    And the barcode "{{productBarcode:4006381333931}}" has been expired
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["4006381333931"]
      }
      """
    Then the response status should be 200
    And I remember the response field "id" as "wholeMilk"
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"orgProductId": "{{product:Skim Milk}}", "barcodeValue": "4006381333931", "endOn": "{{offsetDateTime}}"},
        {"orgProductId": "{{wholeMilk}}", "barcodeValue": "4006381333931", "endOn": null}
      ]
      """

  Scenario: A product sent to the barcode route with no barcodes is created with none
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": []
      }
      """
    Then the response status should be 200
    And I remember the response field "id" as "wholeMilk"
    And response contains details with exact lists:
      """json
      {"productName": "Whole Milk", "persistedBarcodes": []}
      """
    And Organization_Product should exist in database with id {{wholeMilk}} and options:
      """json
      {"productName": "Whole Milk", "status": "ACTIVE"}
      """
    And Product_Barcode table should have no records in database

  Scenario: A product rule refusal on the barcode route saves neither the product nor its barcodes
    Given a product named "Whole Milk" exists
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "whole milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["4006381333931"]
      }
      """
    Then the response status should be 400
    And the response error message should be "A product with the name whole milk already exists."
    And Organization_Product table should contain exactly these records:
      """json
      [
        {"productName": "Whole Milk"}
      ]
      """
    And Product_Barcode table should have no records in database

  Scenario: A user without the barcode role cannot create a product with barcodes
    Given I am authenticated as an organization user
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["4006381333931"]
      }
      """
    Then the response status should be 403
    And Organization_Product table should have no records in database
    And Product_Barcode table should have no records in database

  Scenario: Barcodes sent to the plain product create are not registered
    When I POST to /secured/products with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["4006381333931"]
      }
      """
    Then the response status should be 200
    And I remember the response field "id" as "wholeMilk"
    And Organization_Product should exist in database with id {{wholeMilk}} and options:
      """json
      {"productName": "Whole Milk", "status": "ACTIVE"}
      """
    And Product_Barcode table should have no records in database
