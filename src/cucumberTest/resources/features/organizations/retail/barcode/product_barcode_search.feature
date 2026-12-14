Feature: Searching products by barcode
  As an organization user
  I want to search products by one or more barcodes
  So that I can find a product by scanning it instead of typing its name

  Background:
    Given I am authenticated as a platform admin
    And the organization user "platform-admin@test.local" has the organization role "MANAGE_PRODUCT_BARCODES"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Whole Milk" with the barcode "4006381333931" exists
    And a product named "Butter" with the barcode "036000291452" exists
    And a product named "Yogurt" with the barcode "5901234123457" exists

  Scenario: Each searched barcode brings back the product it is registered to, in name order
    When I POST to /secured/products/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 50,
        "parameters": {"barcodeValues": ["4006381333931", " 036000291452 ", "", "036000291452"]}
      }
      """
    Then the response status should be 200
    And the response field "contents.productName" should be "[Butter, Whole Milk]"

  Scenario: Barcodes narrow the search together with the other filters
    When I POST to /secured/products/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 50,
        "parameters": {"searchText": "milk", "barcodeValues": ["4006381333931", "036000291452"]}
      }
      """
    Then the response status should be 200
    And the response field "contents.productName" should be "[Whole Milk]"

  Scenario: A barcode no product owns finds nothing, rather than every product
    When I POST to /secured/products/search with payload:
      """json
      {"previousCursor": "", "requestedSize": 50, "parameters": {"barcodeValues": ["9780306406157"]}}
      """
    Then the response status should be 200
    And the response field "contents.productName" should be "[]"

  Scenario: An expired barcode no longer finds its product
    Given the barcode "{{productBarcode:4006381333931}}" has been expired
    When I POST to /secured/products/search with payload:
      """json
      {"previousCursor": "", "requestedSize": 50, "parameters": {"barcodeValues": ["4006381333931", "5901234123457"]}}
      """
    Then the response status should be 200
    And the response field "contents.productName" should be "[Yogurt]"

  Scenario: More than 20 barcodes in one search are refused
    When I POST to /secured/products/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 50,
        "parameters": {
          "barcodeValues": [
            "b01", "b02", "b03", "b04", "b05", "b06", "b07", "b08", "b09", "b10", "b11",
            "b12", "b13", "b14", "b15", "b16", "b17", "b18", "b19", "b20", "b21"
          ]
        }
      }
      """
    Then the response status should be 400
    And the response error message should be "barcodeValues exceeds maximum size of 20"

  Scenario: Every barcode of the organization can be loaded at once for searching on the client, expired ones included
    Given the barcode "{{productBarcode:4006381333931}}" has been expired
    When I GET from /secured/product-barcodes/all
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      [
        {"orgProductId": "{{product:Butter}}", "barcodeValue": "036000291452", "endOn": null},
        {"orgProductId": "{{product:Yogurt}}", "barcodeValue": "5901234123457", "endOn": null},
        {"orgProductId": "{{product:Whole Milk}}", "barcodeValue": "4006381333931", "endOn": "{{offsetDateTime}}"}
      ]
      """

  @consumes-from-kafka
  Scenario: A location's product search finds its products by their organization barcodes
    Given the location product named "Whole Milk" is available
    And the location product named "Butter" is available
    When I POST to /secured/location-products/search with payload:
      """json
      {"previousCursor": "", "requestedSize": 50, "parameters": {"barcodeValues": ["036000291452"]}}
      """
    Then the response status should be 200
    And the response field "contents.productName" should be "[Butter]"
