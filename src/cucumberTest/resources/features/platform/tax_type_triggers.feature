Feature: Tax type triggers
  As a platform admin
  I want to say when a tax type applies and whether the payer is charged for it
  So that a change is made by adding a dated row and earlier events keep the answer they had

  Background:
    Given I am authenticated as a platform admin
    And a tax type named "GST" exists

  Scenario: A sale trigger is stored with the payer answer and listed with its module
    When I POST to /secured/tax-type-triggers with payload:
      """json
      {
        "taxTypeId": "{{taxType:GST}}",
        "trigger": "SALE",
        "paidBy": "PAYER",
        "startDate": "2025-01-01"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "taxTypeName": "GST",
        "trigger": "SALE",
        "owningModule": "SALES",
        "chargesSomeone": true,
        "paidBy": "PAYER",
        "startDate": "2025-01-01",
        "endDate": null
      }
      """
    And Tax_Type_Trigger should match example:
      """json
      {"trigger": "SALE", "paidBy": "PAYER", "startDate": "2025-01-01", "endDate": null}
      """
    When I GET from /secured/tax-type-triggers
    Then the response status should be 200
    And response list size is 1

  Scenario: A delivery trigger is stored without a payer answer
    When I POST to /secured/tax-type-triggers with payload:
      """json
      {"taxTypeId": "{{taxType:GST}}", "trigger": "DELIVERY", "startDate": "2025-01-01"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"trigger": "DELIVERY", "owningModule": "INVENTORY_MANAGEMENT", "chargesSomeone": false, "paidBy": null}
      """
    And Tax_Type_Trigger should match example:
      """json
      {"trigger": "DELIVERY", "paidBy": null, "endDate": null}
      """

  Scenario: A new row ends the earlier open row the day before it starts
    Given the tax type "GST" has a SALE trigger paid by the payer
    When I POST to /secured/tax-type-triggers with payload:
      """json
      {
        "taxTypeId": "{{taxType:GST}}",
        "trigger": "SALE",
        "paidBy": "BUSINESS",
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 200
    And Tax_Type_Trigger should match example:
      """json
      [
        {"trigger": "SALE", "paidBy": "PAYER", "startDate": "2000-01-01", "endDate": "2029-12-31"},
        {"trigger": "SALE", "paidBy": "BUSINESS", "startDate": "2030-01-01", "endDate": null}
      ]
      """

  Scenario: A row that starts inside a closed row is refused and changes nothing
    Given the tax type "GST" has a SALE trigger paid by the payer
    And I POST to /secured/tax-type-triggers with payload:
      """json
      {"taxTypeId": "{{taxType:GST}}", "trigger": "SALE", "paidBy": "BUSINESS", "startDate": "2030-01-01"}
      """
    When I POST to /secured/tax-type-triggers with payload:
      """json
      {"taxTypeId": "{{taxType:GST}}", "trigger": "SALE", "paidBy": "PAYER", "startDate": "2010-01-01"}
      """
    Then the response status should be 400
    And the response error message should be "GST already has a sale trigger that overlaps these dates"
    And Tax_Type_Trigger table should have exactly 2 records in database

  Scenario Outline: A payer answer must match what the trigger does
    When I POST to /secured/tax-type-triggers with payload:
      """json
      {"taxTypeId": "{{taxType:GST}}", "trigger": "<trigger>", <answer>"startDate": "2025-01-01"}
      """
    Then the response status should be 400
    And the response error message should be "<message>"
    And Tax_Type_Trigger table should have no records in database

    Examples:
      | trigger  | answer                       | message                                                                   |
      | SALE     |                              | Who pays is required for a trigger that charges someone       |
      | DELIVERY | "paidBy": "PAYER",  | Who pays does not apply to a trigger that charges no one      |

  Scenario: Ending a row changes only its end date, and an ended row cannot be changed again
    Given the tax type "GST" has a SALE trigger paid by the payer
    When I GET from /secured/tax-type-triggers
    And I remember the response field "[0].id" as "saleTriggerId"
    And I PUT to /secured/tax-type-triggers with payload:
      """json
      {"id": "{{saleTriggerId}}", "endDate": "2031-03-31"}
      """
    Then the response status should be 200
    And Tax_Type_Trigger should match example:
      """json
      {"trigger": "SALE", "paidBy": "PAYER", "startDate": "2000-01-01", "endDate": "2031-03-31"}
      """
    When I PUT to /secured/tax-type-triggers with payload:
      """json
      {"id": "{{saleTriggerId}}", "endDate": "2032-03-31"}
      """
    Then the response status should be 400
    And the response error message should be "This tax trigger has already ended"
    And Tax_Type_Trigger should match example:
      """json
      {"trigger": "SALE", "endDate": "2031-03-31"}
      """
