@changes-modules
Feature: Organization modules
  As an organization admin
  I want to activate and deactivate the modules my organization uses
  So that endpoints answer only for the modules that are active

  Background:
    Given I am authenticated as a platform admin

  Scenario: A retail shop organization starts with accounting and inventory management
    When I GET from /secured/modules
    Then the response status should be 200
    And response contains details:
      """json
      [
        {"key": "ACCOUNTING", "status": "ACTIVE", "canDeactivate": false},
        {"key": "TAXES", "status": "NEVER_ACTIVATED", "canActivate": true},
        {"key": "LOANS", "status": "NEVER_ACTIVATED", "canActivate": true},
        {"key": "INVENTORY_MANAGEMENT", "status": "ACTIVE"},
        {"key": "RENTAL_MANAGEMENT", "status": "NEVER_ACTIVATED"},
        {"key": "BARCODE_SCANNING", "status": "ACTIVE"}
      ]
      """

  Scenario: Accounting is locked and cannot be deactivated
    When I GET from /secured/modules/ACCOUNTING/deactivation-check
    Then the response status should be 200
    And response contains details:
      """json
      {"canDeactivate": false, "blockedReason": "Accounting cannot be deactivated"}
      """
    When I POST to /secured/modules/ACCOUNTING/deactivate
    Then the response status should be 409
    And the response error message should be "Accounting cannot be deactivated"
    And Module_Grant should not match example:
      """json
      {"module": "ACCOUNTING", "revokedAt": "{{offsetDateTime}}"}
      """

  Scenario: Activating taxes opens the tax endpoints and deactivating closes them again
    When I GET from /secured/tax-rates
    Then the response status should be 403
    And the response should match json:
      """json
      {"message": "Requires Taxes", "body": {"code": "MODULE_NOT_GRANTED", "missing": ["TAXES"]}}
      """
    When I POST to /secured/modules/TAXES/activate
    Then the response status should be 200
    And response contains details:
      """json
      [{"key": "TAXES", "status": "ACTIVE", "canDeactivate": true}]
      """
    And Module_Grant should match example:
      """json
      {"module": "TAXES", "revokedAt": null}
      """
    When I GET from /secured/tax-rates
    Then the response status should be 200
    When I POST to /secured/modules/TAXES/deactivate
    Then the response status should be 200
    And Module_Grant should match example:
      """json
      {"module": "TAXES", "revokedAt": "{{offsetDateTime}}"}
      """
    When I GET from /secured/tax-rates
    Then the response status should be 403

  Scenario: A deactivated module shows its history and can be activated again
    When I POST to /secured/modules/LOANS/activate
    Then the response status should be 200
    When I POST to /secured/modules/LOANS/deactivate
    Then the response status should be 200
    And Module_Grant should match example:
      """json
      {"module": "LOANS", "revokedAt": "{{offsetDateTime}}"}
      """
    When I GET from /secured/modules
    Then response contains details:
      """json
      [{"key": "LOANS", "status": "INACTIVE", "canActivate": true, "history": [{}]}]
      """
    When I POST to /secured/modules/LOANS/activate
    Then the response status should be 200
    And Module_Grant should match example:
      """json
      {"module": "LOANS", "revokedAt": null}
      """

  Scenario: Activating a module that is already active is refused
    When I POST to /secured/modules/INVENTORY_MANAGEMENT/activate
    Then the response status should be 409
    And the response error message should be "Inventory Management is already active"
    And Module_Grant should match example:
      """json
      {"module": "INVENTORY_MANAGEMENT", "revokedAt": null}
      """

  Scenario: Deactivating a module that is not active is refused
    When I POST to /secured/modules/TAXES/deactivate
    Then the response status should be 409
    And the response error message should be "Taxes is not active"
    And Module_Grant should not match example:
      """json
      {"module": "TAXES"}
      """

  Scenario: Inventory management cannot be deactivated while a location sells
    When I GET from /secured/modules/INVENTORY_MANAGEMENT/deactivation-check
    Then the response status should be 200
    And response contains details:
      """json
      {"canDeactivate": false, "blockedReason": "Required by Barcode Scanning, Sales"}
      """
    When I POST to /secured/modules/INVENTORY_MANAGEMENT/deactivate
    Then the response status should be 409
    And the response error message should be "Required by Barcode Scanning, Sales"
    And Module_Grant should not match example:
      """json
      {"module": "INVENTORY_MANAGEMENT", "revokedAt": "{{offsetDateTime}}"}
      """

  Scenario: A regular organization user cannot change modules
    Given I am authenticated as an organization user
    When I POST to /secured/modules/TAXES/activate
    Then the response status should be 403
    And Module_Grant should not match example:
      """json
      {"module": "TAXES"}
      """

  Scenario: An unknown module is rejected
    When I POST to /secured/modules/PAYROLL/activate
    Then the response status should be 400
