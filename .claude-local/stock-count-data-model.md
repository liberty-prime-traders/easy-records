# Stock-count data-model design

## Scope and invariants

This document designs the location-level retail stock-count persistence model. It does not add
Kotlin, Liquibase, registry, REST, or UI code. The design uses the existing stock, unit,
expense, permission, audit, and stock-adjustment vocabulary.

The lifecycle is `DRAFT -> OPEN -> REVIEW -> CLOSED`; sending a count back changes `REVIEW`
to `OPEN`. `OPEN` and `REVIEW` are frozen for sales, purchases, and stock adjustments. Only
one count may be `OPEN` for a location at a time. Approval is the only transition that posts
stock adjustments.

## Status and type vocabulary

Use converter-backed `HasCode` enums; do not use `@Enumerated`.

| Concept | Values | Recommended five-character code | Storage |
|---|---|---|---|
| `StockCountStatus` | `DRAFT`, `OPEN`, `REVIEW`, `CLOSED` | `DFT`, `OPN`, `REV`, `CLD` | `varchar(5) not null` |
| `StockCountType` | `FULL`, `PARTIAL` | `FULL`, `PART` | `varchar(5)` |
| `StockCountUncountedDecision` | `ZERO`, `IGNORE` | `ZERO`, `IGN` | `varchar(5) not null` on the review row |

`StockCountType` is selected by the reviewer during `REVIEW`, not at start. `FULL` and `PARTIAL`
are the displayed values; `PART` is the persisted code for `PARTIAL`. A partial count considers
only the explicitly provided lines for adjustment. The value is nullable until review. How a
reviewer's `FULL` or `PARTIAL` choice interacts with per-line `ZERO` and `IGNORE` decisions is
an open question. Each enum has a converter beside the enum, following the existing
stock-adjustment converter pattern.

## Tables

All tables are location-schema tables, use UUID primary keys, and include `created_by_id` and
`created_on`. Mutable domain tables are `@Audited`; immutable association tables and review
decision history are not audited unless the implementation needs mutable state on them.

### `stock_count`

The count header and lifecycle state.

| Column | Type | Nullability and meaning |
|---|---|---|
| `id` | `uuid` | primary key |
| `reference_number` | `varchar(30)` | required, unique; generated from the registered `SC` prefix and sequence, producing `SC0042` |
| `status` | `varchar(5)` | required `StockCountStatus` code |
| `count_date` | `date` | required business date |
| `blind` | `boolean` | required, default `true`; mutable only while `OPEN` |
| `count_type` | `varchar(5)` | nullable until reviewer selects `FULL` or `PART` during `REVIEW` |
| `started_on` | `timestamptz` | nullable until `OPEN` |
| `reviewed_on` | `timestamptz` | nullable until `REVIEW` |
| `closed_on` | `timestamptz` | nullable until `CLOSED` |
| `created_by_id` | `uuid` | required |
| `created_on` | `timestamptz` | required default `${now}` |

Named constraints: `stock_count_reference_number_notnull`, `uq_stock_count_reference_number`,
`stock_count_status_notnull`, `stock_count_count_date_notnull`, `stock_count_blind_notnull`,
and `stock_count_created_by_id_notnull`.

Each location has its own schema, following `StockEntryEntity` and the other location-level
stock entities; the schema context identifies the location, so the header has no `location_id`
column. The partial unique index `uq_stock_count_one_pending` is on the constant expression
`(1)` where `status in ('OPN', 'REV')`. This permits at most one pending count in that location
schema. The start-time service check uses the same predicate, and the index is the concurrency
backstop. A count remains pending while in `REVIEW`.

### `stock_count_line`

One snapshot per location product. A line is created when the count starts, not when a counter
first enters a value.

| Column | Type | Nullability and meaning |
|---|---|---|
| `id` | `uuid` | primary key |
| `stock_count_id` | `uuid` | required FK; unique with `location_product_id` |
| `location_product_id` | `uuid` | required FK |
| `expected_storage_quantity` | `numeric(28,4)` | required snapshot at start |
| `user_provided_quantity` | `numeric(19,4)` | nullable until counted; latest entered value wins |
| `unit_id` | `uuid` | nullable until counted; unit selected by the counter |
| `storage_units_per_user_provided_unit` | `bigint` | nullable until counted; required and >= 1 with a count |
| `storage_counted_quantity` | `numeric(28,4)` | nullable until counted; exact converted quantity |
| `created_by_id` | `uuid` | required |
| `created_on` | `timestamptz` | required default `${now}` |

Named constraints: `stock_count_line_stock_count_id_notnull`,
`fk_stock_count_line_stock_count_id`, `stock_count_line_location_product_id_notnull`,
`fk_stock_count_line_location_product_id`, `stock_count_line_expected_storage_quantity_notnull`,
`ck_stock_count_line_expected_storage_quantity_nonnegative`, `uq_stock_count_line_count_product`,
`ck_stock_count_line_counted_fields_consistent`, and
`stock_count_line_created_by_id_notnull`. A blur save is an update of the nullable counted fields;
it does not create a second line. The counted-fields check requires the user quantity, unit,
storage ratio, and converted storage quantity to be either all null or all present; the ratio
must be at least one when present.

### `stock_count_line_review`

Append-only review decisions for an uncounted line. A replacement decision marks the prior row
overridden rather than erasing it.

| Column | Type | Nullability and meaning |
|---|---|---|
| `id` | `uuid` | primary key |
| `stock_count_line_id` | `uuid` | required FK |
| `decision` | `varchar(5)` | required `ZERO` or `IGN` |
| `overridden_on` | `timestamptz` | nullable; set when a later decision supersedes this row |
| `created_by_id` | `uuid` | required |
| `created_on` | `timestamptz` | required |

Add a partial unique index `uq_stock_count_line_review_active` on `stock_count_line_id` where
`overridden_on is null`, so each line has at most one active decision. A send-back may replace a
decision while the count is `OPEN`; the prior row is timestamped and approval reads the active
row. Named constraints: `stock_count_line_review_stock_count_line_id_notnull`,
`fk_stock_count_line_review_stock_count_line_id`, `stock_count_line_review_decision_notnull`,
`ck_stock_count_line_review_decision`, `stock_count_line_review_created_by_id_notnull`, and
`stock_count_line_review_created_on_notnull`.
Audit the decision table so both the override timestamp and decision changes are retained.

### `stock_count_line_reason`

One or more reason splits for a counted variance. The sum of `storage_quantity` for all rows
on a line must equal the absolute line variance before approval; the variance sign determines
whether the adjustment is an increase or decrease. `stock_movement_reason_id` is an
organization-scoped UUID without a database FK across schemas. The service validates it with
`StockMovementReasonService.guardReason` and maps the mockup labels to `Count Discrepancy`,
`Damaged`, and `Theft` only when those existing reasons are present.

| Column | Type | Nullability and meaning |
|---|---|---|
| `id` | `uuid` | primary key |
| `stock_count_line_id` | `uuid` | required FK |
| `stock_movement_reason_id` | `uuid` | required organization-scoped UUID; no cross-schema FK |
| `user_provided_quantity` | `numeric(19,4)` | required positive split in the selected unit |
| `unit_id` | `uuid` | required |
| `storage_units_per_user_provided_unit` | `bigint` | required >= 1 |
| `storage_quantity` | `numeric(28,4)` | required exact storage-unit split |
| `created_by_id` | `uuid` | required |
| `created_on` | `timestamptz` | required |

Named constraints: `stock_count_line_reason_stock_count_line_id_notnull`,
`fk_stock_count_line_reason_stock_count_line_id`,
`stock_count_line_reason_stock_movement_reason_id_notnull`,
`stock_count_line_reason_user_provided_quantity_notnull`,
`ck_stock_count_line_reason_user_provided_quantity_positive`,
`stock_count_line_reason_unit_id_notnull`,
`stock_count_line_reason_storage_units_per_user_provided_unit_notnull`,
`ck_stock_count_line_reason_storage_units_per_user_provided_unit_positive`,
`stock_count_line_reason_storage_quantity_notnull`,
`ck_stock_count_line_reason_storage_quantity_positive`, and
`stock_count_line_reason_created_by_id_notnull`. The reason ID is organization-scoped and has no
cross-schema FK. Allow repeated reasons and index `(stock_count_line_id, id)`; do not add a
uniqueness constraint unless the UI guarantees one split per reason.

### `stock_count_line_surplus_cost`

A one-to-one child for positive (surplus) variance cost. This keeps cost nullable data out of
the reason table and allows a surplus split to use any unit.

| Column | Type | Nullability and meaning |
|---|---|---|
| `stock_count_line_reason_id` | `uuid` | primary key and required FK |
| `unit_cost` | `numeric(28,10)` | required for a surplus split |
| `unit_id` | `uuid` | required unit of `unit_cost` |
| `storage_units_per_user_provided_unit` | `bigint` | required >= 1 |
| `created_by_id` | `uuid` | required |
| `created_on` | `timestamptz` | required |

Shortage splits have no row here. Their cost is obtained by FIFO consumption at approval.
For a surplus, the service defaults cost from the newest active FIFO layer by reversing
`stockEntryFifoComparator`; the manager may replace it before approval.

Named constraints: `fk_stock_count_line_surplus_cost_stock_count_line_reason_id`,
`stock_count_line_surplus_cost_unit_cost_notnull`,
`ck_stock_count_line_surplus_cost_unit_cost_nonnegative`,
`stock_count_line_surplus_cost_unit_id_notnull`, `fk_stock_count_line_surplus_cost_unit_id`,
`stock_count_line_surplus_cost_storage_units_per_user_provided_unit_notnull`,
`ck_stock_count_line_surplus_cost_storage_units_per_user_provided_unit_positive`, and
`stock_count_line_surplus_cost_created_by_id_notnull`. The reason ID is also the primary key,
so one cost row can exist for each surplus reason split.

### `stock_count_expense`

An explicit link between a count and an existing location expense. The add-expense action starts
from the count context and creates the expense through the existing expense model; the user does
not select an existing expense first. There is no count counter table.

| Column | Type | Nullability and meaning |
|---|---|---|
| `id` | `uuid` | primary key |
| `stock_count_id` | `uuid` | required FK |
| `expense_id` | `uuid` | required FK to `expense` |
| `created_by_id` | `uuid` | required |
| `created_on` | `timestamptz` | required |

Constraint `uq_stock_count_expense_count_expense` prevents attaching one expense twice to a
count. Named constraints also include `stock_count_expense_stock_count_id_notnull`,
`fk_stock_count_expense_stock_count_id`, `stock_count_expense_expense_id_notnull`,
`fk_stock_count_expense_expense_id`, and `stock_count_expense_created_by_id_notnull`.
Payees remain on `expense`; the inferred counter is the payee of expenses using the
`CL` (Count Labour) system expense type. Add `CL` to `SystemExpenseType` and seed it through the
existing system expense type flow. Its expense account and eligible payee/source types must be
confirmed before implementation.

## Keys, sequences, and references

- Add `seq_stock_count_reference_number` under `locations/sequences/`.
- Register `stock_count` with `default_prefix = 'SC'` through the platform
  `seeded_tables/registry_entries/` changelog with `schema_level = LOC`; the registry column
  remains `varchar(5)` and the generated reference is padded to `SC0042`.
- Add `stock_count_line`, `stock_count_line_review`, `stock_count_line_reason`,
  `stock_count_line_surplus_cost`, and `stock_count_expense` to `TableNames` and `TableName`
  in the sorted location section.
- Register every new table in the platform seeded-table registry, including each audit table
  that is created. Registry entries must be sorted according to the existing registry files.
- Add local foreign keys in the separate `locations/foreign_keys/` tree; the organization-
  scoped stock-movement reason ID is deliberately not a cross-schema FK and is guarded by the
  service. Add indexes in the separate `locations/indexes/` tree. Use `fk_<table>_<column>`,
  `uq_<table>_<column>`, and `<table>_<column>_notnull` names, shortening with the registry
  code only when PostgreSQL's identifier limit requires it.

## Audit model

Audit `stock_count`, `stock_count_line`, `stock_count_line_review`, `stock_count_line_reason`,
and `stock_count_line_surplus_cost` because their mutable decisions and quantities are part of
the operational record. Do not audit `stock_count_expense`: it is an immutable association to
an already-audited expense and can be reconstructed from its link row.

For each audited table add a matching `<table>_aud` table with `rev` and `revtype`, plus the
standard `rev` and `(id, rev)` indexes under `locations/audit/indexes/`. Do not audit
`created_on`, `created_by_id`, or `reference_number` columns. The stock-adjustment tables are
not altered by this design; approval creates ordinary append-only `stock_adjustment` rows.

## Changesets and load order

All new changesets carry label `2.0.0`, with rollback. New table changesets are separate from
sequences, foreign keys, indexes, audit tables, audit foreign keys, audit indexes, and registry
entries.

Location load order:

1. `locations/tables/stock_count.yml`
2. `locations/tables/stock_count_line.yml`
3. `locations/tables/stock_count_line_review.yml`
4. `locations/tables/stock_count_line_reason.yml`
5. `locations/tables/stock_count_line_surplus_cost.yml`
6. `locations/tables/stock_count_expense.yml`
7. `locations/sequences/stock_count.yml`
8. `locations/foreign_keys/stock_count*.yml` for same-schema references only
9. `locations/indexes/stock_count*.yml`, including the partial pending-location index
10. `locations/audit/tables/stock_count*.yml`
11. `locations/audit/foreign_keys/stock_count*.yml`
12. `locations/audit/indexes/stock_count*.yml`
13. `locations/registry-entries/stock_count*.yml`

The parent table must load before its child tables' foreign keys. Existing `stock_adjustment`,
`stock_movement`, or other tables are not altered by the initial model. If implementation
requires a new source/reference column on an existing table, it must be a separate `2.0.0`
changeset with a precondition, data migration when applicable, and rollback.

## Approval and stock posting

Approval validates that every non-zero counted variance has reason splits whose exact storage
quantities sum to the absolute variance. The variance is `counted - expected`; its sign selects
increase versus decrease. An uncounted line must have exactly one review decision. A `ZERO`
decision posts a decrease to zero only when the expected quantity is positive; zero-quantity
lines record the decision without creating an adjustment. `IGNORE` posts nothing. Surplus
creates an `OTHER` increase with the editable unit cost. Shortage creates an `OTHER` decrease
and consumes FIFO; no cost is stored on the shortage split.

Approval is Kafka-driven. The event body stays small and identifies the stock count; the
processor reloads the count and its raw product lines, then creates each adjustment through
`StockAdjustmentService` / its public API, with category `OTHER`, the existing stock-movement
reason, and append-only adjustment semantics. The adjustment's `notes` field stores
`Stock count <reference>`. The stock adjustment API applies the inventory changes synchronously
and publishes its existing ledger event on commit; the ledger processor rereads the adjustment
and posts it idempotently by adjustment reference. Count approval also needs idempotency across
partial retries: persist the source line/reason split to adjustment association, or confirm an
equivalent existing natural key before implementation. The count event must not duplicate an
adjustment if the processor retries.

Review decisions are guarded by `EsrPermission.REVIEW_STOCK_COUNT`; closing and posting are
guarded by `EsrPermission.CLOSE_STOCK_COUNT`. Use static `@PreAuthorize` expressions on the
relevant endpoint methods.
The location endpoints currently use method-level guards; review and close also require distinct
authorities, so a shared class-level guard would not express the boundary. Do not make permission
selection depend on request data; the service remains validation-only.

## Freeze and lifecycle rules

The freeze covers both `OPEN` and `REVIEW`. A count can be sent back from review, but stock
remains frozen until approval closes it; otherwise the expected snapshot could become stale
before posting. Enforce the freeze in the service layer for sales, purchases, and stock
adjustments. The count's own approval postings are the exception that applies the approved
adjustments while the count is still in `REVIEW`. Keep the partial unique index because the
service check alone is race-prone.

## Mockup mapping

| Board | Persisted data |
|---|---|
| Count list | `stock_count` header, status, date, `count_type`; derived counted/variance totals from lines and review rows |
| New count | `count_date`, `blind`; create header as `DRAFT`, start creates line snapshots and changes to `OPEN` |
| Count expenses | Existing expense model plus `stock_count_expense`; create from the count context, payee comes from expense, and `CL` identifies inferred counters |
| Count sheet (blind) | `stock_count_line` counted fields; expected quantity stays server-side and is hidden |
| Count sheet (manager/mobile) | Same line data with expected quantity and variance shown according to authority and blind setting |
| Review variances | `stock_count_line_reason` and optional `stock_count_line_surplus_cost` rows; exact split sum is validated |
| Review uncounted | `stock_count_line_review.decision = ZERO/IGN`; zero-stock/has-stock split is derived from expected quantity |
| Review zero stock | Same review row with `ZERO`; service posts an `OTHER` decrease to zero |
| Close count | Header changes `OPEN -> REVIEW`; no stock mutation occurs |
| Mobile count list | Same `stock_count` and derived progress query; no mobile-only table |
| Mobile new count | Same header creation and start flow; no alternate persistence model |

## Open questions and recommendations

1. **How does the reviewer-selected count type interact with per-line `ZERO` and `IGNORE`?**
   The reviewer chooses `FULL` or `PARTIAL` during review; `PARTIAL` considers only explicitly
   provided lines. Confirm whether a `ZERO` decision on an uncounted line still posts when the
   count type is `PARTIAL`.
2. **What account and eligible payee/source types should Count Labour (`CL`) use?** Add it through
   `SystemExpenseType` and the existing seed flow after confirming these required values.
3. **Are Count Discrepancy, Damaged, and Theft already seeded stock-movement reasons?** Verify
   the organization seed. Recommend mapping only existing reasons and failing configuration
   validation for a missing label rather than inserting an implicit reason.
4. **What is the natural key for preventing duplicate adjustments on a retried count event?**
   The event carries the count ID and reloads the source lines; use the existing stock-adjustment
   API and persist a source line/split association unless an equivalent unique key already exists.
