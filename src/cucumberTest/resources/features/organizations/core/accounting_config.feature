Feature: Accounting configuration
  As an organization admin
  I want to read and change the accounting configuration
  So that fiscal periods follow how the organization keeps its books

  Scenario: A new organization starts with monthly periods, Monday week starts and two prep days
    When I GET from /secured/accounting-config
    Then response returns with status 200
    And response contains details:
      """json
      {"fiscalPeriodCycle": "MONTHLY", "periodWeekStartDay": "MONDAY", "periodPrepDays": 2}
      """
    And Org_Accounting_Config should match example:
      """json
      {"fiscalPeriodCycle": "MONTHLY", "periodWeekStartDay": "MONDAY", "periodPrepDays": 2}
      """

  Scenario: Updating only the fiscal period cycle keeps the week start day and prep days
    When I PUT to /secured/accounting-config with payload:
      """json
      {"fiscalPeriodCycle": "QUARTERLY"}
      """
    Then response returns with status 200
    And response contains details:
      """json
      {"fiscalPeriodCycle": "QUARTERLY", "periodWeekStartDay": "MONDAY", "periodPrepDays": 2}
      """
    And Org_Accounting_Config should match example:
      """json
      {"fiscalPeriodCycle": "QUARTERLY", "periodWeekStartDay": "MONDAY", "periodPrepDays": 2}
      """
    When I GET from /secured/accounting-config
    Then response returns with status 200
    And response contains details:
      """json
      {"fiscalPeriodCycle": "QUARTERLY", "periodWeekStartDay": "MONDAY", "periodPrepDays": 2}
      """

  Scenario: Updating the week start day and prep days stores both values
    When I PUT to /secured/accounting-config with payload:
      """json
      {"periodWeekStartDay": "SUNDAY", "periodPrepDays": 3}
      """
    Then response returns with status 200
    And response contains details:
      """json
      {"periodWeekStartDay": "SUNDAY", "periodPrepDays": 3}
      """
    And Org_Accounting_Config should match example:
      """json
      {"fiscalPeriodCycle": "MONTHLY", "periodWeekStartDay": "SUNDAY", "periodPrepDays": 3}
      """
