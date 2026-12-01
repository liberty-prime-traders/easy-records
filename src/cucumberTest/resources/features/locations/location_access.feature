Feature: What a location may do
  As an owner with a shop and a store
  I want a store to keep its stock work but refuse selling
  So that nobody can record a sale at a place that only holds stock

  Background:
    Given a store location named "Warehouse" exists

  Scenario: The locations list says what each location runs and can do
    When I GET from /secured/locations
    Then the response status should be 200
    And response contains details:
      """json
      [
        {"name": "{{locationName}}", "locationType": "SHOP", "modules": ["RETAIL", "SELLING"]},
        {"name": "{{locationName:Warehouse}}", "locationType": "STORE", "modules": ["RETAIL"]}
      ]
      """

  Scenario Outline: A store refuses every selling route
    When requests and database checks run at the location "{{otherLocationId:Warehouse}}"
    And I POST to <path> with payload:
      """json
      <payload>
      """
    Then the response status should be 400
    And the response error message should be "Selling is not available at this location"

    Examples:
      | path                                       | payload                                       |
      | /secured/sale-sessions                     | {}                                            |
      | /secured/sale-payments/void                | {}                                            |
      | /secured/sales/search                      | {"previousCursor": "", "requestedSize": 10}   |
      | /secured/location-products/search-for-sale | {"previousCursor": "", "requestedSize": 10}   |

  Scenario: A store keeps the retail lookups that do not sell
    When requests and database checks run at the location "{{otherLocationId:Warehouse}}"
    And I POST to /secured/location-products/search-available with payload:
      """json
      {"previousCursor": "", "requestedSize": 10, "parameters": {}}
      """
    Then the response status should be 200
