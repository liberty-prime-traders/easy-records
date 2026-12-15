Feature: Payment methods
  As an authenticated organization user
  I want to manage the payment methods my sales are taken through
  So that every payment method is linked to an asset account and has a unique name

  Scenario: Creating a payment method links it to its asset account
    When I POST to /secured/payment-methods with payload:
      """json
      {"name": "Till", "description": "Counter cash", "accountCode": "001.001.001"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Till", "description": "Counter cash", "accountCode": "001.001.001", "linkedAccount": "Cash (1.1.1)"}
      """
    When I GET from /secured/payment-methods
    Then response contains details:
      """json
      [{"name": "Till", "description": "Counter cash", "accountCode": "001.001.001", "linkedAccount": "Cash (1.1.1)"}]
      """
    And Payment_Method should match example:
      """json
      {"name": "Till", "description": "Counter cash", "accountCode": "001.001.001"}
      """

  Scenario Outline: A payment method needs a name and an account
    When I POST to /secured/payment-methods with payload:
      """json
      <payload>
      """
    Then the response status should be 400
    And the response error message should be "<message>"
    When I GET from /secured/payment-methods
    Then response list size is 0
    And Payment_Method table should have no records in database

    Examples:
      | payload                                        | message                              |
      | {"name": "", "accountCode": "001.001.001"}     | A Payment Method must have a name   |
      | {"name": "   ", "accountCode": "001.001.001"}  | A Payment Method must have a name   |
      | {"accountCode": "001.001.001"}                 | A Payment Method must have a name   |
      | {"name": "Till", "accountCode": ""}            | A Payment Method must have an account |
      | {"name": "Till", "accountCode": "   "}         | A Payment Method must have an account |
      | {"name": "Till"}                               | The request body could not be read   |

  Scenario Outline: A payment method account must be a selectable leaf asset
    When I POST to /secured/payment-methods with payload:
      """json
      {"name": "Till", "accountCode": "<accountCode>"}
      """
    Then the response status should be 400
    And the response error message should be "<message>"
    When I GET from /secured/payment-methods
    Then response list size is 0
    And Payment_Method table should have no records in database

    Examples:
      | accountCode | message                                                                      |
      | 999.999     | Payment method account not found: 999.999                                    |
      | 002.004     | Payment method account must be of type Asset                                 |
      | 001         | Assets (1) has child accounts; Payment method account must be a leaf account |

  Scenario Outline: Payment method names are unique on their letters with spaces and case ignored
    Given a payment method named "Till" exists
    When I POST to /secured/payment-methods with payload:
      """json
      {"name": "<name>", "accountCode": "001.001.001"}
      """
    Then the response status should be 400
    And the response error message should be "A Payment Method using the name '<shownName>' already exists"
    When I GET from /secured/payment-methods
    Then response list size is 1
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "Till"}]
      """

    Examples:
      | name    | shownName |
      | till    | till      |
      | TILL    | TILL      |
      | T i l l | T i l l   |
      | Till    | Till      |

  Scenario: A payment method can be renamed to another case of its own name
    Given a payment method named "Till" exists
    When I PUT to /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "name": "TILL", "accountCode": "001.001.001"}
      """
    Then the response status should be 200
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "TILL"}]
      """

  Scenario: Renaming a payment method frees its old name
    Given a payment method named "Till" exists
    When I PUT to /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "name": "Counter", "accountCode": "001.001.001"}
      """
    Then the response status should be 200
    When I POST to /secured/payment-methods with payload:
      """json
      {"name": "Till", "accountCode": "001.001.001"}
      """
    Then the response status should be 200
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "Counter"}, {"name": "Till"}]
      """

  Scenario: A payment method cannot take the name of another payment method
    Given a payment method named "Card" exists
    And a payment method named "Till" exists
    When I PUT to /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "name": "card", "accountCode": "001.001.001"}
      """
    Then the response status should be 400
    And the response error message should be "A Payment Method using the name 'card' already exists"
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "Till"}, {"name": "Card"}]
      """

  Scenario: Renaming without an account keeps the linked account
    Given a payment method named "Till" exists
    When I PUT to /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "name": "Counter"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Counter", "linkedAccount": "Cash (1.1.1)"}
      """
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "Counter", "accountCode": "001.001.001"}]
      """

  Scenario: A null description clears the payment method's description
    Given a payment method named "Till" exists
    And I PUT to /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "name": "Till", "description": "Temporary"}
      """
    When I PUT to /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "name": "Till", "description": null}
      """
    Then the response status should be 200
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "Till", "description": null}]
      """

  Scenario: An update cannot point the payment method at an account that does not exist
    Given a payment method named "Till" exists
    When I PUT to /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "name": "Till", "accountCode": "999.999"}
      """
    Then the response status should be 400
    And the response error message should be "Payment method account not found: 999.999"
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "Till", "accountCode": "001.001.001"}]
      """

  Scenario: An update cannot clear the account
    Given a payment method named "Till" exists
    When I PUT to /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "name": "Till", "accountCode": ""}
      """
    Then the response status should be 400
    And the response error message should be "A Payment Method must have an account"
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "Till", "accountCode": "001.001.001"}]
      """

  Scenario: An update without an id is rejected
    When I PUT to /secured/payment-methods with payload:
      """json
      {"name": "Till", "accountCode": "001.001.001"}
      """
    Then the response status should be 400
    And the response error message should be "Queried Using Empty Id"
    When I GET from /secured/payment-methods
    Then response list size is 0
    And Payment_Method table should have no records in database

  Scenario: An update to a payment method that does not exist is rejected
    When I PUT to /secured/payment-methods with payload:
      """json
      {"id": "00000000-0000-0000-0000-000000000001", "name": "Till", "accountCode": "001.001.001"}
      """
    Then the response status should be 400
    And the response error message should be "Attempted to Update non-existent record"
    When I GET from /secured/payment-methods
    Then response list size is 0
    And Payment_Method table should have no records in database

  Scenario: Deleting a payment method removes it and keeps the others
    Given a payment method named "Card" exists
    And a payment method named "Till" exists
    When I DELETE to /secured/payment-methods/{{paymentMethodId}}
    Then the response status should be 204
    When I GET from /secured/payment-methods
    Then response list size is 1
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "Card"}]
      """

  Scenario: A payment method name is stored without surrounding spaces
    When I POST to /secured/payment-methods with payload:
      """json
      {"name": "  Till  ", "accountCode": "001.001.001"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Till"}
      """
    And Payment_Method should match example:
      """json
      {"name": "Till"}
      """

  Scenario: An update may leave the name out and keeps the stored name
    Given a payment method named "Till" exists
    When I PUT to /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "description": "Cash drawer"}
      """
    Then the response status should be 200
    And Payment_Method should match example:
      """json
      {"name": "Till", "description": "Cash drawer"}
      """

  Scenario: An update may not null the name
    Given a payment method named "Till" exists
    When I PUT to /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "name": null}
      """
    Then the response status should be 400
    And the response error message should be "A Payment Method must have a name"
    And Payment_Method should match example:
      """json
      {"name": "Till"}
      """

  Scenario: Deleting a payment method that does not exist is rejected
    When I DELETE to /secured/payment-methods/00000000-0000-0000-0000-000000000001
    Then the response status should be 400
    And the response error message should be "Attempted to Delete non-existent record"
    When I GET from /secured/payment-methods
    Then response list size is 0
    And Payment_Method table should have no records in database

  Scenario: Deleting a payment method with an id that is not a UUID is rejected
    Given a payment method named "Till" exists
    When I DELETE to /secured/payment-methods/not-a-uuid
    Then the response status should be 400
    And the response error message should be "Invalid value for id"
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "Till"}]
      """

  Scenario: A new payment method is marked as accepted at point of sale when a location sells
    When I POST to /secured/payment-methods with payload:
      """json
      {"name": "Till", "accountCode": "001.001.001"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Till", "acceptedAtPointOfSale": true}
      """
    And Payment_Method should match example:
      """json
      {"name": "Till", "acceptedAtPointOfSale": true}
      """

  @changes-modules
  Scenario: A new payment method is not marked as accepted at point of sale when no location sells
    Given the location module SALES is inactive at every location
    When I POST to /secured/payment-methods with payload:
      """json
      {"name": "Till", "accountCode": "001.001.001"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Till", "acceptedAtPointOfSale": false}
      """
    And Payment_Method should match example:
      """json
      {"name": "Till", "acceptedAtPointOfSale": false}
      """

  @changes-modules
  Scenario: Marking a new payment method as accepted at point of sale is refused when no location sells
    Given the location module SALES is inactive at every location
    When I POST to /secured/payment-methods with payload:
      """json
      {"name": "Till", "accountCode": "001.001.001", "acceptedAtPointOfSale": true}
      """
    Then the response status should be 400
    And the response error message should be "A Payment Method can only be accepted at Point of Sale when the Sales module is enabled"
    When I GET from /secured/payment-methods
    Then response list size is 0
    And Payment_Method table should have no records in database

  @changes-modules
  Scenario: Marking a payment method as accepted at point of sale is refused when no location sells
    Given the location module SALES is inactive at every location
    And a payment method named "Till" exists
    When I PUT into /secured/payment-methods with payload:
      """json
      {"id": "{{paymentMethodId}}", "acceptedAtPointOfSale": true}
      """
    Then the response status should be 400
    And the response error message should be "A Payment Method can only be accepted at Point of Sale when the Sales module is enabled"
    And Payment_Method table should contain exactly these records:
      """json
      [{"name": "Till", "acceptedAtPointOfSale": false}]
      """
