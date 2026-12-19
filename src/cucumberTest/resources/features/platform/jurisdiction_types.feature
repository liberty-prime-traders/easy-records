Feature: Jurisdiction types
  As a platform admin
  I want to see the kinds of jurisdiction the platform defines
  So that every jurisdiction is classified by a type

  Jurisdiction types come from code, so the API only lists them.

  Background:
    Given I am authenticated as a platform admin

  Scenario: A jurisdiction type is listed with its code
    Given a jurisdiction type named "Province" exists
    When I GET from /secured/jurisdiction-types
    Then response contains details:
      """json
      [{"name": "Province", "code": "PROVINCE"}]
      """
