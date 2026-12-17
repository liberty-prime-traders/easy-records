Feature: Jurisdictions
  As a platform admin
  I want to see the jurisdictions the platform defines
  So that every jurisdiction has a type and a parent in a clear hierarchy

  Jurisdictions come from code, so the API only lists them.

  Background:
    Given I am authenticated as a platform admin

  Scenario: A jurisdiction is listed with its type name and its code
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    When I GET from /secured/jurisdictions
    Then response contains details:
      """json
      [{"name": "Kenya", "jurisdictionType": "Country", "code": "KE"}]
      """

  Scenario: A jurisdiction under a parent is listed with the parent's name
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a jurisdiction named "Nairobi" exists with parent "Kenya"
    When I GET from /secured/jurisdictions
    Then response contains details:
      """json
      [{"name": "Kenya"}, {"name": "Nairobi", "parentJurisdiction": "Kenya"}]
      """
