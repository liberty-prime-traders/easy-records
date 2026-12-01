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

`StockCountType` is not selected at start. It is written when review decisions are complete:
`FULL` means every line is counted or treated as zero; `PART` means at least one line is
ignored. The value is nullable while the count is `DRAFT`, `OPEN`, or an incomplete `REVIEW`.
Each enum has a converter beside the enum, following the existing stock-adjustment converter
pattern.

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
| `location_id` | `uuid` | required FK to the location context used by location-schema tables |
| `status` | `varchar(5)` | required `StockCountStatus` code |
| `count_date` | `date` | required business date |
| `blind` | `boolean` | required, default `true`; mutable only while `OPEN` |
| `count_type` | `varchar(5)` | nullable until review decisions are complete; `FULL` or `PART` |
| `started_on` | `timestamptz` | nullable until `OPEN` |
| `reviewed_on` | `timestamptz` | nullable until `REVIEW` |
| `closed_on` | `timestamptz` | nullable until `CLOSED` |
| `created_by_id` | `uuid` | required |
| `created_on` | `timestamptz` | required default `${now}` |

Named constraints: `stock_count_reference_number_notnull`,
`uq_stock_count_reference_number`, `stock_count_location_id_notnull`,
`stock_count_status_notnull`, `stock_count_count_date_notnull`,
`stock_count_blind_notnull`, and `stock_count_created_by_id_notnull`.

The partial unique index `uq_stock_count_pending_location` covers `location_id` where
`status in ('OPN', 'REV')`. The start-time service check uses the same predicate, and the
index is the concurrency backstop. A count remains pending while in `REVIEW`; approval or
cancellation must complete before another count can open.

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

Named constraints include `stock_count_line_stock_count_id_notnull`,
`stock_count_line_location_product_id_notnull`,
`stock_count_line_expected_storage_quantity_notnull`,
`uq_stock_count_line_count_product`, and the usual audit-column constraints. A blur save is
an update of the nullable counted fields; it does not create a second line.

### `stock_count_line_review`

One row for an uncounted line's review decision. Keeping this decision in a child table avoids
mostly-null review columns on the count line.

| Column | Type | Nullability and meaning |
|---|---|---|
| `stock_count_line_id` | `uuid` | primary key and required FK |
| `decision` | `varchar(5)` | required `ZERO` or `IGN` |
| `created_by_id` | `uuid` | required |
| `created_on` | `timestamptz` | required |

`uq_stock_count_line_review_line` is implicit in the primary key. A send-back may replace the
decision while the count is `OPEN`; approval reads the final decision.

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

Use `uq_stock_count_line_reason` only if the UI guarantees one split per reason; otherwise
allow repeated reasons and use a normal index on `(stock_count_line_id, id)`.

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

### `stock_count_expense`

An explicit link between a count and an existing location expense. The expense is created
through the existing expense flow and then attached to the count; there is no count counter
table.

| Column | Type | Nullability and meaning |
|---|---|---|
| `id` | `uuid` | primary key |
| `stock_count_id` | `uuid` | required FK |
| `expense_id` | `uuid` | required FK to `expense` |
| `created_by_id` | `uuid` | required |
| `created_on` | `timestamptz` | required |

Constraint `uq_stock_count_expense_count_expense` prevents attaching one expense twice to a
count. Payees remain on `expense`; until a dedicated Count Labour system expense type is approved,
the inferred counter is the payee of expenses using the existing `WGS` (Wages) system expense
type. No unsupported `CL` seed is assumed.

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

Each posted adjustment is created through `StockAdjustmentService` / its public API, with
category `OTHER`, the existing stock-movement reason, and append-only adjustment semantics. The
existing adjustment `notes` field stores the deterministic context `Stock count <reference>`;
approval also keeps the count-to-adjustment IDs in its audit/event record if a later link table
is introduced. The design assumes the existing
`StockAdjustmentHandlerForKafka` and `StockAdjustmentAccountingProcessor` remain the posting
boundary: the approval transaction records adjustments and publishes the existing event, while
the processor remains idempotent according to the stock-adjustment rules. Implementation must
confirm the exact synchronous/Kafka boundary before writing the service.

The approve route is statically guarded with a new location permission named
`APPROVE_STOCK_COUNT` (recommended code `APSC`). Do not make permission selection depend on
request data. If zero-line and variance-line approval need different authority, split them into
separate routes with static `@PreAuthorize` expressions; the service remains validation-only.

## Freeze and lifecycle rules

The recommended freeze covers both `OPEN` and `REVIEW`. A count can be sent back from review,
but stock remains frozen until approval closes it; otherwise the expected snapshot could become
stale before posting. The service-layer guard should be shared by sale, purchase, stock adjustment, and stock
transfer entry points and should acquire the same product/location locks used by stock writes.
A count cannot enter `OPEN` while any counted product has an active reservation; callers must
resolve or release those reservations first. Approval rechecks reservations under the stock
write locks before consuming FIFO. The freeze guard is bypassed only for that count's own
approval postings while those locks are held. The partial unique index is still required
because the service check alone is race-prone.

## Mockup mapping

| Board | Persisted data |
|---|---|
| Count list | `stock_count` header, status, date, `count_type`; derived counted/variance totals from lines and review rows |
| New count | `count_date`, `blind`; create header as `DRAFT`, start creates line snapshots and changes to `OPEN` |
| Count expenses | Existing `expense` plus `stock_count_expense`; payee comes from expense, existing Wages code `WGS` identifies inferred counters until a dedicated type is approved |
| Count sheet (blind) | `stock_count_line` counted fields; expected quantity stays server-side and is hidden |
| Count sheet (manager/mobile) | Same line data with expected quantity and variance shown according to authority and blind setting |
| Review variances | `stock_count_line_reason` and optional `stock_count_line_surplus_cost` rows; exact split sum is validated |
| Review uncounted | `stock_count_line_review.decision = ZERO/IGN`; zero-stock/has-stock split is derived from expected quantity |
| Review zero stock | Same review row with `ZERO`; service posts an `OTHER` decrease to zero |
| Close count | Header changes `OPEN -> REVIEW`; no stock mutation occurs |
| Mobile count list | Same `stock_count` and derived progress query; no mobile-only table |
| Mobile new count | Same header creation and start flow; no alternate persistence model |

## Open questions and recommendations

1. **Where is count type recorded?** Recommend nullable `stock_count.count_type`, derived at
   review completion (`FULL` unless any line is ignored, otherwise `PART`).
2. **Does freeze include REVIEW?** Yes, through approval, to protect the start snapshot and
   prevent a second pending count. `OPEN` and `REVIEW` both participate in the pending-count
   uniqueness predicate.
3. **Are Count Discrepancy, Damaged, and Theft already seeded stock-movement reasons?** Verify
   the organization seed. Recommend mapping only existing reasons and failing configuration
   validation for a missing label rather than inserting an implicit reason.
4. **Which expense type identifies Count Labour?** The current seed has no `CL` entry.
   Use the existing `WGS` (Wages) type for the first implementation, or add a separately
   approved system type with its account and eligibility rules before changing this mapping.
5. **Is adjustment posting synchronous or Kafka-driven?** Confirm the current event processor
   boundary before implementation. Use the existing stock-adjustment event path, preserving
   idempotency and the `Stock count <reference>` notes convention.
6. **What is the final permission code and role bundle?** Recommend adding location-scoped
   `APPROVE_STOCK_COUNT` with code `APSC`, then assigning it to the manager role through the
   existing authority catalog.
7. **Should review decisions be retained across repeated send-back cycles?** Recommend one
   current decision row per line with audit history; sending back clears only decisions that are
   invalidated by new counted quantities.
8. **Does the location FK use a local location id or rely on schema context?** Recommend matching
   the existing location-level table convention after confirming the current stock table FKs;
   do not introduce a cross-schema FK if the current schema model does not support it.
