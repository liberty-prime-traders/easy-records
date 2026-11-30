Feature: Fiscal periods
  As an authenticated organization user
  I want to name and close the fiscal periods my organization posts into
  So that activity is only closed off from a period that has ended

  Scenario: The period covering today is listed as current and not closable
    When I GET from /secured/fiscal-periods
    Then the response status should be 200
    And response contains item with details:
      """json
      {"current": true, "closable": false}
      """

  @regular-fiscal-period
  Scenario: Year-end closing the period that covers today is refused
    Given the open fiscal period is named "Trial Period"
    And the open fiscal period is not a year-end period
    # The year-end endpoint refuses a regular period before it checks the ended-date rule.
    When I year-end close the open fiscal period
    Then the response status should be 400
    And the response error message should be "Period 'Trial Period' is not a year-end period"
    And Fiscal_Period should match example:
      """json
      {"name": "Trial Period", "closedAt": null}
      """

  Scenario: Renaming the period covering today is saved
    When I rename the open fiscal period to "Trial Period"
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Trial Period", "current": true}
      """
    And Fiscal_Period should match example:
      """json
      {"name": "Trial Period"}
      """

  @regular-fiscal-period
  Scenario: Closing the period that covers today is refused
    Given the open fiscal period is named "Trial Period"
    And the open fiscal period is not a year-end period
    When I close the open fiscal period
    Then the response status should be 400
    And the response error message should be "Period 'Trial Period' has not ended yet and cannot be closed"
    And Fiscal_Period should match example:
      """json
      {"name": "Trial Period", "closedAt": null}
      """

  @regular-fiscal-period @past-fiscal-periods
  Scenario: Closing a period that has ended closes it and leaves the current period open
    Given the past fiscal period is named "Ended Period"
    And I GET from /secured/fiscal-periods
    And response contains item with details:
      """json
      {"name": "Ended Period", "closable": true, "closedAt": null, "closedBy": null}
      """
    When I close the past fiscal period
    Then the response status should be 200
    And response contains details:
      """json
      [{"name": "Ended Period", "closable": false, "current": false, "closedBy": "Fake Organization User"}]
      """
    When I GET from /secured/fiscal-periods
    Then response contains item with details:
      """json
      {"name": "Ended Period", "closable": false, "closedBy": "Fake Organization User"}
      """
    And response contains item with details:
      """json
      {"current": true, "closedAt": null, "closedBy": null}
      """
