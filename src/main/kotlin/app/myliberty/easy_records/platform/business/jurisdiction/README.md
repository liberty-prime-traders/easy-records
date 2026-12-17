# jurisdiction

Jurisdictions are reference data owned by code: `JurisdictionDefinitions` lists them, with the type and parent of each, and `JurisdictionSeeder` makes the table match at startup. The API only lists them.

- `code` is the natural key (an ISO 3166 code for countries), unique and immutable.
- Definitions are seeded parents first. A parent that is not defined, or a cycle of ancestors, fails startup.
- The seeder inserts missing codes and restores only `name` on existing rows; type and parent are written once and never rewritten.
- It writes through the repository, so `PlatformBootstrap` clears the `Jurisdiction` cache after seeding. `JurisdictionFetcher.getIdsByCode` reads the table for the same reason.
