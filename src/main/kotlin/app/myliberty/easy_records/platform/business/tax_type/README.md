# tax_type

Tax types are reference data owned by code: `TaxTypeDefinitions` lists every tax the platform can apply, and `TaxTypeSeeder` makes the table match at startup. There is no create, update or delete endpoint; the API only lists them.

- `code` is the natural key (`TaxTypeCode`), unique and immutable.
- The seeder inserts a missing code with all of its columns. For an existing row it restores only `name` and `description`; calculation method, recovery type, application level and triggers are written once and never rewritten, so changing them in a definition does not reach a database that already has the row.
- A code with no definition (the test-only members of `TaxTypeCode`) is never seeded.
- The seeder reads and writes through the repository, so `PlatformBootstrap` clears the `TaxType` cache after seeding. `getIdsByCode` reads the table for the same reason.
- Supported tax categories are a field of the code definition (`TaxTypeDefinition.supportedCategories`), not a column: `STANDARD`, `REDUCED`, `ZERO_RATED` and `EXEMPT` for VAT, none for a transaction-level tax such as TOT. `JurisdictionTaxTypeFetcher.getSupportedTaxCategories` reads them; a test-only code with no definition gets all four at line level and none at transaction level.
