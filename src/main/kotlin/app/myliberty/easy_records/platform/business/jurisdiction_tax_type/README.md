# jurisdiction_tax_type

A link says a jurisdiction supports a tax type. Links are reference data owned by code: `JurisdictionTaxDefinitions` lists them and `JurisdictionTaxTypeSeeder` inserts the missing ones at startup, after tax types and jurisdictions exist.

- `code` (`JurisdictionTaxCode`) is the natural key, unique and immutable.
- The seeder never touches `active`. No endpoint changes it, so stopping or restarting a tax in a jurisdiction is a data change, and the seeder will not undo it.
- Organization tables reference a link by id with no cross-schema foreign key, so a link's id must survive any rebuild of this table.
- The seeder writes through the repository, so `PlatformBootstrap` clears the `JurisdictionTaxType` cache after seeding.
