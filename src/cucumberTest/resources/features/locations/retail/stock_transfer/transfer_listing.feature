@consumes-from-kafka
Feature: Listing stock transfers for a location and across the organization
  As a manager
  I want to see recent transfers with their destination and status
  So that I can find a transfer without knowing its reference

  Background:
    Given a location named "Branch" exists
    And the id of the location named "Branch" is remembered as "branchLocationId"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Rice 1kg" exists
    And the catalog of location "Branch" should contain a product matching:
      """json
      {"productName": "Rice 1kg"}
      """
    And the location product named "Rice 1kg" is available
    And I POST to /secured/stock-transfers/draft with payload:
      """json
      {"destinationLocationId": "{{branchLocationId}}", "notes": "Listing test"}
      """
    And I remember the response field "summary.referenceNumber" as "transferReference"

  Scenario: The location summary lists the draft transfer with its destination and notes
    When I GET from /secured/stock-transfers/summary with query parameters:
      | n | 10 |
    Then the response status should be 200
    And response contains details:
      """json
      [
        {
          "referenceNumber": "{{transferReference}}",
          "destinationLocationName": "{{locationName:Branch}}",
          "status": "DRAFT",
          "notes": "Listing test"
        }
      ]
      """

  Scenario: The organization summary lists the draft transfer with its destination and notes
    When I GET from /secured/stock-transfers/summary/for-organization with query parameters:
      | n | 10 |
    Then the response status should be 200
    And response contains details:
      """json
      [
        {
          "referenceNumber": "{{transferReference}}",
          "destinationLocationName": "{{locationName:Branch}}",
          "status": "DRAFT",
          "notes": "Listing test"
        }
      ]
      """

  Scenario: The transfer list returns the draft with its status
    When I GET from /secured/stock-transfers
    Then the response status should be 200
    And response contains details:
      """json
      [{"summary": {"referenceNumber": "{{transferReference}}", "status": "DRAFT"}}]
      """
