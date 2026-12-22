# Dynamic restore of clean data

**Status:** Parked. Raised while finishing S2 (org tax type categories), when two new org tables raised the question of whether the restore-clean table lists need them.

---

## Why this exists

The restore-clean flow works from hand-maintained table lists, so every new table needs a list edit, and a missed edit goes unnoticed until a restore leaves data behind. It also restores everything at once. There is no way to reset one table, one organization or one location.

## What we want

- Restore **specific tables** (by `TableNames` constant).
- Restore **specific organizations** (their org schemas, and the location schemas under them).
- Restore **specific locations** (one `loc-N` schema).
- Any combination of the three, for example "table X in org A only".

## Directions to weigh

- **Derive the table set** instead of listing it: from `table_registry`, from `TableNames`, or from the schema catalog. A new table is then covered the day it is registered. `TableRegistryCompletenessTest` already guards that registry and `TableNames` agree.
- **Scope by target**: resolve organization and location schemas from the platform datasource, the way the migration screen does, then act per schema.
- **Respect foreign keys**: restoring one table needs a dependency order, or a `CASCADE` decision. Seeded and code-defined data (tax types, jurisdictions) must be re-seeded, not just emptied.
- **Surface**: a script, an admin endpoint, or a screen. Decide whether production orgs must be unreachable by it.

## Check before choosing

- What the current lists contain and who relies on them (dev databases, cucumber `restore-clean`, both).
- Whether the cucumber runner's per-scenario reset can reuse the same dynamic mechanism.
