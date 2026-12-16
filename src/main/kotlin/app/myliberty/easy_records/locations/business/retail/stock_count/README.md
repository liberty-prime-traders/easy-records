# stock_count

A physical count of every active location product, reviewed and then posted as stock adjustments. Only one count can be
pending (`OPEN`, `REVIEW` or `CLOSING`) at a location at a time.

## Lifecycle (`StockCountStatus`)

| Status    | Reached by                                 | What can happen                                                                 |
|-----------|--------------------------------------------|---------------------------------------------------------------------------------|
| `DRAFT`   | `create`                                   | `start`                                                                         |
| `OPEN`    | `start`, or `sendBack` from `REVIEW`       | counters update lines and the blind flag; `close` (needs `CLOSE_STOCK_COUNT`)   |
| `REVIEW`  | `close`                                    | reason splits, surplus costs, uncounted decisions, `sendBack`, `approve` (all need `REVIEW_STOCK_COUNT`) |
| `CLOSING` | `approve`                                  | waits for `StockCountApprovedInventoryProcessor`                                |
| `CLOSED`  | the processor, once every adjustment exists | nothing                                                                         |

`EsrRole.MANAGE_STOCK_COUNTS` (`MSTC`, location tier) bundles both permissions. The location founder is not given it,
so it must be granted before anyone can close a count.

## Gotchas

- `start` snapshots `expectedStorageQuantity` from the latest balances and refuses while any stock reservation is open.
- While a count is pending, `StockCountFreezeInterceptor` rejects writes to every endpoint marked `@FreezeStockWrites`
  unless the handler carries `@AllowDuringStockCount`. It asks `StockCountService.isStockWriteFrozen`.
- A blind count hides expected quantities and variances only while `OPEN`; reviewers see them in `REVIEW`.
- On approve, every counted line with a variance needs reason splits that sum exactly to the absolute variance, in
  storage units. A surplus split also needs a unit cost whose unit and ratio match the split. A zero-variance line must
  have no splits.
- A `FULL` count needs a decision (`ZERO` or `IGNORE`) on every uncounted line. Only `ZERO` on a line with stock posts a
  decrease, using the seeded Count Discrepancy reason (code `CD`). A `PARTIAL` count leaves uncounted lines alone.
- Decisions are append-only: a new decision stamps `overriddenOn` on the previous one.
- Approval publishes `StockCountApprovedEvent` bound to the commit. The processor is idempotent: it skips splits that
  already have a `stock_count_adjustment` row, and sets `CLOSED` only when the number of adjustments equals the number
  required, so a redelivery after a partial failure finishes the job.
- `approve` loads every reason split and decision in the location (`findAll`) and filters in memory. It grows with
  history and should move to a query by line ids.
- Expenses raised against a count go through `StockCountExpenseService`, which links each created expense to the
  count in `stock_count_expense`.
