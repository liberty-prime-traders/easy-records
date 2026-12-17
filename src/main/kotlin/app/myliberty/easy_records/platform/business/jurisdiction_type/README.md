# jurisdiction_type

Jurisdiction types are reference data owned by code: `JurisdictionTypeDefinitions` lists them and `JurisdictionTypeSeeder` makes the table match at startup. The API only lists them.

- `code` is the natural key, unique and immutable.
- The seeder inserts missing codes and restores `name` and `description` on existing rows.
- It writes through the repository, so `PlatformBootstrap` clears the `JurisdictionType` cache after seeding. `JurisdictionTypeFetcher.getIdsByCode` reads the table for the same reason.
