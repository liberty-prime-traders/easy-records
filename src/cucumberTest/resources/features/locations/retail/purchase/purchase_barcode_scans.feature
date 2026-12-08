@consumes-from-kafka
Feature: Scanning barcodes onto a purchase
  As a buyer
  I want a scanned barcode to find its product for the purchase
  So that I can add items to an order without searching for them

  Background:
    Given I am authenticated as a platform admin
    And the organization user "platform-admin@test.local" has the organization role "MANAGE_PRODUCT_BARCODES"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" with the barcode "4006381333931" exists
    And a product named "Tea" with the barcode "036000291452" exists
    And the location product named "Milk" is available
    And the location product named "Tea" is available

  Scenario: Scanned barcodes return their products as the purchase lookup lists them, in one request
    When I GET from /secured/location-products/scan-for-purchase with query parameters:
      | barcodeValues | 4006381333931,036000291452,4006381333931 |
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "foundProducts": [
          {
            "barcodeValue": "4006381333931",
            "productForPurchase": {
              "id": "{{locationProductId:Milk}}",
              "orgProductId": "{{product:Milk}}",
              "referenceNumber": "{{locationProductReference:Milk}}",
              "productName": "Milk",
              "productGroupName": "Dairy"
            }
          },
          {
            "barcodeValue": "036000291452",
            "productForPurchase": {"id": "{{locationProductId:Tea}}", "productName": "Tea"}
          }
        ],
        "refusedBarcodes": []
      }
      """

  Scenario: Refused barcodes are answered beside the found ones
    Given the location product "{{locationProductId:Tea}}" is deactivated
    When I GET from /secured/location-products/scan-for-purchase with query parameters:
      | barcodeValues | 4006381333931,5901234123457,4006381333932,036000291452 |
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "foundProducts": [
          {"barcodeValue": "4006381333931", "productForPurchase": {"id": "{{locationProductId:Milk}}"}}
        ],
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
          },
          {
            "barcodeValue": "036000291452",
            "refusalMessage": "The product with barcode 036000291452 is not active at this location",
            "canRegisterBarcode": false
          }
        ]
      }
      """

  Scenario: An unregistered barcode scanned by a user who cannot register barcodes is not offered for registration
    Given I am authenticated as an organization user
    When I GET from /secured/location-products/scan-for-purchase with query parameters:
      | barcodeValues | 5901234123457 |
    Then the response status should be 200
    And response contains details:
      """json
      {
        "refusedBarcodes": [
          {"barcodeValue": "5901234123457", "canRegisterBarcode": false}
        ]
      }
      """

  Scenario: An expired barcode no longer finds its product
    Given the barcode "{{productBarcode:4006381333931}}" has been expired
    When I GET from /secured/location-products/scan-for-purchase with query parameters:
      | barcodeValues | 4006381333931 |
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "foundProducts": [],
        "refusedBarcodes": [
          {
            "barcodeValue": "4006381333931",
            "refusalMessage": "Barcode 4006381333931 is not registered to any product"
          }
        ]
      }
      """
