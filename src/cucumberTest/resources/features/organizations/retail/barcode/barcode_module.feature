@changes-modules
@consumes-from-kafka
Feature: Barcode scanning is a module
  As an organization admin
  I want barcode endpoints to answer only while the barcode scanning module is active
  So that a retail shop without the module cannot reach scanning through any route

  Background:
    Given I am authenticated as a platform admin
    And the organization user "platform-admin@test.local" has the organization role "MANAGE_PRODUCT_BARCODES"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" with the barcode "4006381333931" exists
    And the location product named "Milk" is available
    And a sale customer named "Mara Traders" exists
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"

  Scenario: A retail shop starts with barcode scanning granted
    When I GET from /secured/modules
    Then response contains details:
      """json
      [{"key": "BARCODE_SCANNING", "status": "ACTIVE", "canDeactivate": true}]
      """
    When I GET from /secured/product-barcodes/all
    Then the response status should be 200

  Scenario: Deactivated barcode scanning closes every barcode route and says which module is missing
    When I POST to /secured/modules/BARCODE_SCANNING/deactivate
    Then the response status should be 200
    And Module_Grant should match example:
      """json
      {"module": "BARCODE_SCANNING", "revokedAt": "{{offsetDateTime}}"}
      """
    When I GET from /secured/product-barcodes/all
    Then the response status should be 403
    And the response should match json:
      """json
      {"message": "Requires Barcode Scanning", "body": {"code": "MODULE_NOT_GRANTED", "missing": ["BARCODE_SCANNING"]}}
      """
    When I POST to /secured/products/with-barcodes with payload:
      """json
      {
        "productName": "Whole Milk",
        "productGroupId": "{{productGroup}}",
        "baseUnitId": "{{unitValue}}",
        "barcodeValues": ["036000291452"]
      }
      """
    Then the response status should be 403
    And the response should match json:
      """json
      {"message": "Requires Barcode Scanning", "body": {"code": "MODULE_NOT_GRANTED", "missing": ["BARCODE_SCANNING"]}}
      """
    When I GET from /secured/location-products/scan-for-purchase with query parameters:
      | barcodeValues | 4006381333931 |
    Then the response status should be 403
    And the response should match json:
      """json
      {"message": "Requires Barcode Scanning", "body": {"code": "MODULE_NOT_GRANTED", "missing": ["BARCODE_SCANNING"]}}
      """
    When I POST to /secured/products/search with payload:
      """json
      {"previousCursor": "", "requestedSize": 50, "parameters": {"barcodeValues": ["4006381333931"]}}
      """
    Then the response status should be 403
    And the response should match json:
      """json
      {"message": "Requires Barcode Scanning", "body": {"code": "MODULE_NOT_GRANTED", "missing": ["BARCODE_SCANNING"]}}
      """
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333931"]}
      """
    Then the response status should be 403
    And the response should match json:
      """json
      {"message": "Requires Barcode Scanning", "body": {"code": "MODULE_NOT_GRANTED", "missing": ["BARCODE_SCANNING"]}}
      """

  Scenario: Product search without barcodes keeps working while barcode scanning is deactivated
    When I POST to /secured/modules/BARCODE_SCANNING/deactivate
    Then the response status should be 200
    And Module_Grant should match example:
      """json
      {"module": "BARCODE_SCANNING", "revokedAt": "{{offsetDateTime}}"}
      """
    When I POST to /secured/products/search with payload:
      """json
      {"previousCursor": "", "requestedSize": 50, "parameters": {"searchText": "milk"}}
      """
    Then the response status should be 200
    And the response field "contents.productName" should be "[Milk]"

  Scenario: Scanned barcodes on a sale are refused while barcode scanning is deactivated
    When I POST to /secured/modules/BARCODE_SCANNING/deactivate
    Then the response status should be 200
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"barcodesToAddOrIncrement": ["4006381333931"]}
      """
    Then the response status should be 403
    And the response should match json:
      """json
      {"message": "Requires Barcode Scanning", "body": {"code": "MODULE_NOT_GRANTED", "missing": ["BARCODE_SCANNING"]}}
      """
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details with exact lists:
      """json
      {"saleLines": []}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"saleLines": []}
      """

  Scenario: Reactivating barcode scanning reopens the barcode routes
    When I POST to /secured/modules/BARCODE_SCANNING/deactivate
    Then the response status should be 200
    And Module_Grant should match example:
      """json
      {"module": "BARCODE_SCANNING", "revokedAt": "{{offsetDateTime}}"}
      """
    When I GET from /secured/product-barcodes/all
    Then the response status should be 403
    And the response should match json:
      """json
      {"message": "Requires Barcode Scanning", "body": {"code": "MODULE_NOT_GRANTED", "missing": ["BARCODE_SCANNING"]}}
      """
    When I POST to /secured/modules/BARCODE_SCANNING/activate
    Then the response status should be 200
    And Module_Grant should match example:
      """json
      {"module": "BARCODE_SCANNING", "revokedAt": null}
      """
    When I GET from /secured/modules
    Then response contains details:
      """json
      [{"key": "BARCODE_SCANNING", "status": "ACTIVE", "canDeactivate": true}]
      """
    When I GET from /secured/product-barcodes/all
    Then the response status should be 200
