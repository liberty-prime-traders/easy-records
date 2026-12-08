Feature: Attaching a barcode to an existing product
  As an organization user who manages product barcodes
  I want to add a barcode to a product after it was created
  So that a new pack size or supplier barcode scans to the right product

  Background:
    Given I am authenticated as a platform admin
    And the organization user "platform-admin@test.local" has the organization role "MANAGE_PRODUCT_BARCODES"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists

  Scenario: Attaching a barcode registers it as active on the product and lists it
    When I POST to /secured/product-barcodes/{{product:Milk}} with payload:
      """json
      {"barcodeValue": "4006381333931"}
      """
    Then the response status should be 200
    And I remember the response field "id" as "attachedBarcode"
    And response contains details:
      """json
      {"orgProductId": "{{product:Milk}}", "barcodeValue": "4006381333931", "barcodeType": "EAN_13"}
      """
    And Product_Barcode should exist in database with id {{attachedBarcode}} and options:
      """json
      {"orgProductId": "{{product:Milk}}", "barcodeValue": "4006381333931", "barcodeType": "EAN_13", "endOn": null}
      """
    When I GET from /secured/product-barcodes?orgProductId={{product:Milk}}
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      [
        {
          "id": "{{attachedBarcode}}",
          "orgProductId": "{{product:Milk}}",
          "barcodeValue": "4006381333931",
          "barcodeType": "EAN_13"
        }
      ]
      """

  Scenario: A barcode attached later sits beside the barcodes the product was created with
    Given a product named "Yogurt" with the barcode "4006381333931" exists
    When I POST to /secured/product-barcodes/{{product:Yogurt}} with payload:
      """json
      {"barcodeValue": "96385074"}
      """
    Then the response status should be 200
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"orgProductId": "{{product:Yogurt}}", "barcodeValue": "4006381333931", "barcodeType": "EAN_13", "endOn": null},
        {"orgProductId": "{{product:Yogurt}}", "barcodeValue": "96385074", "barcodeType": "EAN_8", "endOn": null}
      ]
      """
    When I GET from /secured/product-barcodes?orgProductId={{product:Yogurt}}
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      [
        {"orgProductId": "{{product:Yogurt}}", "barcodeValue": "4006381333931"},
        {"orgProductId": "{{product:Yogurt}}", "barcodeValue": "96385074"}
      ]
      """

  Scenario: Another brand's barcode joins a grouped product that holds barcodes of the same type
    Given a product named "Lotion" with the barcodes "042100005264, 078742354866" exists
    When I POST to /secured/product-barcodes/{{product:Lotion}} with payload:
      """json
      {"barcodeValue": "030500562111"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"orgProductId": "{{product:Lotion}}", "barcodeValue": "030500562111", "barcodeType": "UPC_A"}
      """
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"orgProductId": "{{product:Lotion}}", "barcodeValue": "042100005264", "barcodeType": "UPC_A", "endOn": null},
        {"orgProductId": "{{product:Lotion}}", "barcodeValue": "078742354866", "barcodeType": "UPC_A", "endOn": null},
        {"orgProductId": "{{product:Lotion}}", "barcodeValue": "030500562111", "barcodeType": "UPC_A", "endOn": null}
      ]
      """
    When I GET from /secured/product-barcodes?orgProductId={{product:Lotion}}
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      [
        {"orgProductId": "{{product:Lotion}}", "barcodeValue": "042100005264"},
        {"orgProductId": "{{product:Lotion}}", "barcodeValue": "078742354866"},
        {"orgProductId": "{{product:Lotion}}", "barcodeValue": "030500562111"}
      ]
      """

  Scenario: Spaces a scanner leaves around an attached barcode are trimmed before it is stored
    When I POST to /secured/product-barcodes/{{product:Milk}} with payload:
      """json
      {"barcodeValue": " 4006381333931  "}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"barcodeValue": "4006381333931"}
      """
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"orgProductId": "{{product:Milk}}", "barcodeValue": "4006381333931"}
      ]
      """

  Scenario: A barcode active on another product is refused and the refusal names that product
    Given a product named "Butter" with the barcode "4006381333931" exists
    When I POST to /secured/product-barcodes/{{product:Milk}} with payload:
      """json
      {"barcodeValue": "4006381333931"}
      """
    Then the response status should be 400
    And the response error message should be "Already in use: 1 barcode"
    And response contains details with exact lists:
      """json
      {
        "body": [
          {
            "barcodeValue": "4006381333931",
            "owningProductId": "{{product:Butter}}",
            "owningProductName": "Butter",
            "owningProductReference": "{{productReference:Butter}}",
            "message": "Barcode 4006381333931 is already used by {{productReference:Butter}} - Butter"
          }
        ]
      }
      """
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"orgProductId": "{{product:Butter}}", "barcodeValue": "4006381333931", "endOn": null}
      ]
      """

  Scenario: Attaching a barcode the product already holds returns that barcode and adds no row
    Given a product named "Yogurt" with the barcode "4006381333931" exists
    When I POST to /secured/product-barcodes/{{product:Yogurt}} with payload:
      """json
      {"barcodeValue": " 4006381333931 "}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "id": "{{productBarcode:4006381333931}}",
        "orgProductId": "{{product:Yogurt}}",
        "barcodeValue": "4006381333931",
        "barcodeType": "EAN_13"
      }
      """
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"id": "{{productBarcode:4006381333931}}", "orgProductId": "{{product:Yogurt}}", "endOn": null}
      ]
      """

  Scenario: An expired barcode can be attached again and its old row stays expired
    Given a product named "Yogurt" with the barcode "4006381333931" exists
    And the barcode "{{productBarcode:4006381333931}}" has been expired
    When I POST to /secured/product-barcodes/{{product:Yogurt}} with payload:
      """json
      {"barcodeValue": "4006381333931"}
      """
    Then the response status should be 200
    And I remember the response field "id" as "reattachedBarcode"
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"id": "{{productBarcode:4006381333931}}", "barcodeValue": "4006381333931", "endOn": "{{offsetDateTime}}"},
        {"id": "{{reattachedBarcode}}", "barcodeValue": "4006381333931", "endOn": null}
      ]
      """
    When I GET from /secured/product-barcodes?orgProductId={{product:Yogurt}}
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      [
        {"id": "{{reattachedBarcode}}", "barcodeValue": "4006381333931", "endOn": null},
        {"id": "{{productBarcode:4006381333931}}", "barcodeValue": "4006381333931", "endOn": "{{offsetDateTime}}"}
      ]
      """

  Scenario: A barcode with a wrong check digit is refused and nothing is attached
    When I POST to /secured/product-barcodes/{{product:Milk}} with payload:
      """json
      {"barcodeValue": "4006381333932"}
      """
    Then the response status should be 400
    And the response error message should be "Barcode check digit is invalid"
    And Product_Barcode table should have no records in database

  Scenario: Attaching a barcode to a product that does not exist is refused
    When I POST to /secured/product-barcodes/00000000-0000-0000-0000-000000000001 with payload:
      """json
      {"barcodeValue": "4006381333931"}
      """
    Then the response status should be 400
    And the response error message should be "Attempted to Update non-existent record"
    And Product_Barcode table should have no records in database

  Scenario: A user without the barcode role cannot attach a barcode
    Given I am authenticated as an organization user
    When I POST to /secured/product-barcodes/{{product:Milk}} with payload:
      """json
      {"barcodeValue": "4006381333931"}
      """
    Then the response status should be 403
    And Product_Barcode table should have no records in database
