Feature: Scanning the barcode of a product this location has no catalog entry for
  As a cashier
  I want a scan of a product not yet in this location's catalog to be refused
  So that a sale never carries a product the location cannot sell

  Background:
    Given the organization user "org-user@test.local" has the organization role "MANAGE_PRODUCT_BARCODES"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" with the barcode "4006381333931" exists
    And a sale customer named "Mara Traders" exists
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"

  Scenario: A barcode whose product has no location product is refused beside the session and adds nothing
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
            "refusalMessage": "The product with barcode 4006381333931 is not sold at this location",
            "canRegisterBarcode": false
          }
        ]
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleId": null,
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
          "failureMessage": "The product with barcode 4006381333931 is not sold at this location"
        }
      ]
      """
