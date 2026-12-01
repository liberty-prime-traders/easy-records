# Sale Activity Backfill — Rules & Expectations

One-off data fix that writes `sale_activity` history for sales saved before the activity log existed, recovered from the
Envers audit tables. It owns no tables.

## Entry point

- `SaleActivityBackfiller.startBackfillAllLocations()` (`api/`), reached through
  `POST secured/admin-data/sale-activity/backfill` (organization admin, no location header needed). The endpoint
  answers 204 and the work runs asynchronously under the record-initializer service account.
- `SaleActivityBackfiller.previewAllLocations()` is `POST secured/admin-data/sale-activity/backfill/preview`. It reads
  and counts exactly what a real run would write, writes nothing, and answers 200 with one entry per location (sales
  without activity, sales with no audit history, rows to write) plus the names of locations that failed. It runs on the
  request thread, so it takes as long as a real run's reads.

## What is recovered

| Source | Backfilled action |
|---|---|
| `sale_aud` ADD | `SALE_CONFIRMED` if confirmed, `DRAFT_SAVED` if draft |
| `sale_aud` MOD, status to `CFM` / `VD` / `DSC` | `SALE_CONFIRMED` / `SALE_VOIDED` (reason from `sale_void`) / `SALE_DISCARDED` |
| `sale_aud` MOD, contact / sold by / date sold / notes differ from the previous revision | `CONTACT_CHANGED`, `SOLD_BY_CHANGED`, `DATE_SOLD_CHANGED`, `NOTES_CHANGED` |
| `sale_line_aud` ADD / quantity change / unit change / DEL | `LINE_ADDED` / `LINE_QUANTITY_CHANGED` / `LINE_UNIT_CHANGED` / `LINE_REMOVED` |
| `sale_adjustment_aud` ADD / DEL | `ADJUSTMENT_ADDED` / `ADJUSTMENT_REMOVED` |
| `sale_payment` row | `PAYMENT_ADDED` |
| `sale_payment_void` row | `PAYMENT_VOIDED` |

- Changes are found by comparing each revision with the previous revision of the same row (`LAG`), because audit rows
  are full snapshots.
- Sold by and date sold count as changed only from a recorded value: confirming a draft fills them in, and nobody
  changed them.
- Date sold changes are stored as UTC instants (`2026-01-05T10:00:00Z`), the same text the live recorder writes; the
  screen renders them in the viewer's zone.
- Discarding a draft appends `Discarded: <reason>` to its notes. The reason becomes the `SALE_DISCARDED` reason and
  that notes edit is not reported as `NOTES_CHANGED`.
- `sale_payment` has no audit table, so payments come from the rows themselves; a payment removed from a draft
  leaves no trace and is not recovered.
- Every row has `outcome = SUCCEEDED`. Failed attempts, `SESSION_ABANDONED`, `CONSOLIDATION_*` and price overrides
  cannot be recovered.

## Identity and time

- `created_on` and `created_by_id` come from `revinfo` (`created_on` is epoch milliseconds). Payment rows use their own
  `created_on` / `created_by_id`. A revision with no author falls back to the sale's `created_by_id`.
- Each sale gets one synthetic `session_id` and one `session_ref` (`seq_sale_activity_session_ref`) for its whole
  backfilled history. Real session identity cannot be recovered.
- Rows are inserted in revision-time order (same revision: sale, line, adjustment, payment) with bulk-drawn reference
  numbers, so `reference_number` order matches history order.
- Every row's `details` carries `backfilled: true` so reporting can tell it from live history.

## Writes and re-runs

- The insert is native (`SaleActivityBackfillRepository.insertBackfilledRow`): the entity route would stamp
  `created_by_id` from the running account and cannot carry the revision time. `sale_activity` stays append-only.
- A sale is only picked up when it has no `sale_activity` row, so a re-run never double-writes and resumes after a
  failure. Sales with no audit history stay unwritten and are counted again each run.
- `LocationSaleActivityBackfiller.backfillNextBatch` is one transaction of up to 200 sales, paged by sale id; the
  orchestrator loops with the last id until a batch comes back empty.
- A failing location is logged with its error and skipped. Batches it already committed are kept, and the other
  locations still run.

## Reading the result

Completion of a real run is read from the application log: one block per location and a final summary listing each
location as `OK` or `FAILED`, with sales scanned, sales with no audit history and rows written. A preview returns the
same counts in its response and logs them too.

## Lifetime

The package, `SaleActivityBackfillRepository`, `SaleActivityBackfillStore`, `SaleActivityBackfillEvent`,
`SaleActivityBackfillInsert` and the endpoint are removed once every organization has run the backfill, as with the
other backfills. `SaleActivityDetail.BACKFILLED` stays for as long as backfilled rows exist.
