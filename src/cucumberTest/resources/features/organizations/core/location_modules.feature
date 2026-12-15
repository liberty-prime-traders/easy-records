@changes-modules
Feature: Location modules
  As an organization admin
  I want a shop to sell and a store to keep stock only
  So that nobody can record a sale at a place that only holds stock

  Background:
    Given I am authenticated as a platform admin
    And a store location named "Warehouse" exists

  Scenario: A shop starts with sales and a store starts without
    When I GET from /secured/modules/locations/{{location}}
    Then the response status should be 200
    And response contains details:
      """json
      {
        "modules": [{"key": "SALES", "status": "ACTIVE", "canDeactivate": true}],
        "organizationModules": [{"key": "ACCOUNTING"}, {"key": "INVENTORY_MANAGEMENT"}]
      }
      """
    When I GET from /secured/modules/locations/{{otherLocationId:Warehouse}}
    Then the response status should be 200
    And response contains details:
      """json
      {
        "modules": [
          {
            "key": "SALES",
            "status": "NEVER_ACTIVATED",
            "canActivate": false,
            "blockedReason": "Sales cannot be activated for this type of location"
          }
        ]
      }
      """

  Scenario: A store refuses to activate sales
    When I POST to /secured/modules/locations/{{otherLocationId:Warehouse}}/SALES/activate
    Then the response status should be 409
    And the response error message should be "Sales cannot be activated for this type of location"
    And Module_Grant should not match example:
      """json
      {"module": "SALES", "locationId": "{{otherLocationId:Warehouse}}"}
      """

  Scenario Outline: A location without sales refuses every selling route
    When requests and database checks run at the location "{{otherLocationId:Warehouse}}"
    And I POST to <path> with payload:
      """json
      <payload>
      """
    Then the response status should be 403
    And the response should match json:
      """json
      {"message": "Requires Sales", "body": {"code": "MODULE_NOT_GRANTED", "missing": ["SALES"]}}
      """

    Examples:
      | path                                       | payload                                       |
      | /secured/sale-sessions                     | {}                                            |
      | /secured/sale-payments/void                | {}                                            |
      | /secured/sales/search                      | {"previousCursor": "", "requestedSize": 10}   |
      | /secured/location-products/search-for-sale | {"previousCursor": "", "requestedSize": 10}   |

  Scenario: A store keeps the inventory lookups that do not sell
    When requests and database checks run at the location "{{otherLocationId:Warehouse}}"
    And I POST to /secured/location-products/search-available with payload:
      """json
      {"previousCursor": "", "requestedSize": 10, "parameters": {}}
      """
    Then the response status should be 200

  Scenario: Deactivating sales at a shop closes its selling routes
    When I POST to /secured/modules/locations/{{location}}/SALES/deactivate
    Then the response status should be 200
    And Module_Grant should match example:
      """json
      {"module": "SALES", "locationId": "{{location}}", "revokedAt": "{{offsetDateTime}}"}
      """
    When I POST to /secured/sales/search with payload:
      """json
      {"previousCursor": "", "requestedSize": 10}
      """
    Then the response status should be 403

  Scenario: The held modules list what the organization and each location hold
    When I GET from /secured/modules/held
    Then the response status should be 200
    And the response should match json:
      """json
      {
        "organization": {"ACCOUNTING": true, "INVENTORY_MANAGEMENT": true, "TAXES": false},
        "locations": {
          "{{location}}": {"SALES": true},
          "{{otherLocationId:Warehouse}}": {"SALES": false}
        }
      }
      """

  Scenario: Deactivating sales at a shop shows in the held modules at once
    Given I POST to /secured/modules/locations/{{location}}/SALES/deactivate
    And the response status should be 200
    When I GET from /secured/modules/held
    Then the response status should be 200
    And the response should match json:
      """json
      {"locations": {"{{location}}": {"SALES": false}}}
      """
