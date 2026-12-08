Feature: Scanning the barcode of a product this location has no catalog entry for onto a purchase
  As back-office staff
  I want a scan of a product not yet in this location's catalog to be refused beside the found ones
  So that a purchase never orders a product the location does not stock

  Background:
    Given I am authenticated as a platform admin
    And the organization user "platform-admin@test.local" has the organization role "MANAGE_PRODUCT_BARCODES"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" with the barcode "4006381333931" exists

  Scenario: A barcode whose product has no location product is refused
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
            "refusalMessage": "The product with barcode 4006381333931 is not active at this location",
            "canRegisterBarcode": false
          }
        ]
      }
      """
