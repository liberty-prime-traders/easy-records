@consumes-from-kafka
Feature: Searching the product sales report over a range of days
  As a manager
  I want the report to list exactly the products that sold in the days I pick
  So that a voided, unconfirmed or untouched product never shows up as a sale

  # Milk: 7 sold for 70.00 at a cost of 32.00. Bread: 2 sold for 10.00 at a cost of 4.00.
  # Soda was sold and voided, Eggs only sits in a draft, Salt never sold.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a product named "Bread" exists
    And a product named "Soda" exists
    And a product named "Eggs" exists
    And a product named "Salt" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product named "Bread" is available
    And the location product named "Soda" is available
    And the location product named "Eggs" is available
    And the location product named "Salt" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And the location product "{{locationProductId:Bread}}" is priced at "5.00"
    And the location product "{{locationProductId:Soda}}" is priced at "8.00"
    And the location product "{{locationProductId:Eggs}}" is priced at "3.00"
    And the location product "{{locationProductId:Salt}}" is priced at "4.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 5        | 4.00      |
      | 10       | 6.00      |
    And stock of "{{locationProductId:Bread}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 10       | 2.00      |
    And stock of "{{locationProductId:Soda}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 5        | 3.00      |
    And stock of "{{locationProductId:Eggs}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 5        | 2.00      |
    And a sale session for "{{customerId:Mara Traders}}" has "7" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "2" of "{{locationProductId:Bread}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "1" of "{{locationProductId:Soda}}"
    And the sale session is confirmed
    And the sale is voided with reason "Customer cancelled"
    And a sale session for "{{customerId:Mara Traders}}" has "1" of "{{locationProductId:Eggs}}"
    And the sale session is saved as a draft

  Scenario: Only products with a confirmed sale in the range are listed, ranked by what needs attention
    When I POST to /secured/sales/product-report/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {"from": "{{today}}", "to": "{{today}}"}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "hasMore": false,
        "contents": [
          {
            "productName": "Milk", "lineCount": 1, "baseQuantity": 7, "grossSales": 70.00, "netSales": 70.00,
            "cogs": 32.00, "grossProfit": 38.00, "rank": 1
          },
          {
            "productName": "Bread", "lineCount": 1, "baseQuantity": 2, "grossSales": 10.00, "netSales": 10.00,
            "cogs": 4.00, "grossProfit": 6.00, "rank": 2
          }
        ]
      }
      """

  Scenario Outline: A window takes in its first and last day and nothing outside them
    When I POST to /secured/sales/product-report/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {"from": "{{<from>}}", "to": "{{<to>}}"}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {"hasMore": false, "contents": <products>}
      """

    Examples:
      | from      | to        | products                                            |
      | today     | today     | [{"productName": "Milk"}, {"productName": "Bread"}] |
      | yesterday | today     | [{"productName": "Milk"}, {"productName": "Bread"}] |
      | today     | tomorrow  | [{"productName": "Milk"}, {"productName": "Bread"}] |
      | yesterday | yesterday | []                                                  |
      | tomorrow  | tomorrow  | []                                                  |

  Scenario: The search text narrows the list to the matching product
    When I POST to /secured/sales/product-report/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {"from": "{{today}}", "to": "{{today}}", "searchText": "bre"}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {"hasMore": false, "contents": [{"productName": "Bread", "rank": 2}]}
      """

  Scenario: The search and the summary agree on a product's figures for the same days
    When I POST to /secured/sales/product-report/summary with payload:
      """json
      {
        "locationProductIds": ["{{locationProductId:Milk}}", "{{locationProductId:Salt}}"],
        "from": "{{dayAgo}}",
        "before": "{{dayAhead}}"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      [
        {
          "productName": "Milk", "lineCount": 1, "baseQuantity": 7, "grossSales": 70.00, "netSales": 70.00,
          "cogs": 32.00, "grossProfit": 38.00
        },
        {"productName": "Salt", "lineCount": 0, "baseQuantity": 0, "grossSales": 0, "cogs": 0}
      ]
      """
    When I POST to /secured/sales/product-report/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {"from": "{{yesterday}}", "to": "{{tomorrow}}", "searchText": "milk"}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "contents": [
          {
            "productName": "Milk", "lineCount": 1, "baseQuantity": 7, "grossSales": 70.00, "netSales": 70.00,
            "cogs": 32.00, "grossProfit": 38.00
          }
        ]
      }
      """
