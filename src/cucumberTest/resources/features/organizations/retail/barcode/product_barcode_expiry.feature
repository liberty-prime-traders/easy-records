Feature: Expiring a product's barcode
  As an organization user who manages product barcodes
  I want to retire a barcode a product no longer carries
  So that it stops scanning to the product while its history is kept

  Background:
    Given I am authenticated as a platform admin
    And the organization user "platform-admin@test.local" has the organization role "MANAGE_PRODUCT_BARCODES"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Yogurt" with the barcodes "4006381333931, 036000291452" exists

  Scenario: Expiring a barcode ends it, keeps its row and lists it as retired
    When I PUT into /secured/product-barcodes/{{productBarcode:4006381333931}}/expire
    Then the response status should be 200
    And response contains details:
      """json
      {"orgProductId": "{{product:Yogurt}}", "barcodeValue": "4006381333931", "endOn": "{{offsetDateTime}}"}
      """
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"id": "{{productBarcode:4006381333931}}", "barcodeValue": "4006381333931", "endOn": "{{offsetDateTime}}"},
        {"id": "{{productBarcode:036000291452}}", "barcodeValue": "036000291452", "endOn": null}
      ]
      """
    When I GET from /secured/product-barcodes?orgProductId={{product:Yogurt}}
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      [
        {"id": "{{productBarcode:036000291452}}", "barcodeValue": "036000291452", "endOn": null},
        {"id": "{{productBarcode:4006381333931}}", "barcodeValue": "4006381333931", "endOn": "{{offsetDateTime}}"}
      ]
      """

  Scenario: Expiring an expired barcode succeeds and keeps the date it first ended
    Given the barcode "{{productBarcode:4006381333931}}" has been expired
    And Product_Barcode should match example, remembering its "endOn" as "firstEndOn":
      """json
      {"id": "{{productBarcode:4006381333931}}", "endOn": "{{offsetDateTime}}"}
      """
    When I PUT into /secured/product-barcodes/{{productBarcode:4006381333931}}/expire
    Then the response status should be 200
    And response contains details:
      """json
      {"barcodeValue": "4006381333931", "endOn": "{{offsetDateTime}}"}
      """
    And Product_Barcode should exist in database with id {{productBarcode:4006381333931}} and options:
      """json
      {"barcodeValue": "4006381333931", "endOn": "{{firstEndOn}}"}
      """

  Scenario: Expiring a barcode that does not exist is refused and leaves every barcode active
    When I PUT into /secured/product-barcodes/00000000-0000-0000-0000-000000000001/expire
    Then the response status should be 400
    And the response error message should be "Attempted to Update non-existent record"
    And Product_Barcode table should contain exactly these records:
      """json
      [
        {"barcodeValue": "4006381333931", "endOn": null},
        {"barcodeValue": "036000291452", "endOn": null}
      ]
      """

  Scenario: A user without the barcode role cannot expire a barcode
    Given I am authenticated as an organization user
    When I PUT into /secured/product-barcodes/{{productBarcode:4006381333931}}/expire
    Then the response status should be 403
    And Product_Barcode should exist in database with id {{productBarcode:4006381333931}} and options:
      """json
      {"barcodeValue": "4006381333931", "endOn": null}
      """
