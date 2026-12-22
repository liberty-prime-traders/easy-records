# Sweeps for bad data left by partial failures

## Why a sweep, and why the event sweeper is not it

Some flows write to more than one schema. The datasources have separate transaction managers, so
the writes cannot be atomic: each commits in turn, and a crash or lost connection between two
commits leaves the schemas disagreeing. Nothing notices. `EventProcessingLogSweeperJob` (every five
minutes) retries `FAILED` events; it works from log rows and knows nothing about state. A
disagreement between an order and the stock it moved has no log row to retry.

A sweep finds that disagreement and either resumes the flow or reports it.

## Principles

- **The side that moved stock is the source of truth.** The org status flips last, after the
  location work has committed, so a half-done flow always looks like "stock moved, status not yet".
- **Every step of the flow is idempotent**, so resuming is just running the flow again. A sweep
  repairs by calling the same service method (under the same order lock), never by writing rows.
- **Only act on states older than a threshold.** A flow in flight looks identical to a half-done
  one for a few hundred milliseconds. Pick the threshold well above any request's duration.
- **Resume only when the remedy is the idempotent re-run.** Anything else (a layer reversed more
  than it was drawn, an event that never published) is reported, not repaired.

## Example 1: stock transfers

Truth lives in the location schemas (dispatch, receipt, `TRANSFER_OUT` / `TRANSFER_IN` /
`TRANSFER_CANCELLED` movements); the org schema holds `stock_transfer_order.status`. The sweep reads
both and compares.

| Order | Dispatch | Receipt / stock | What happened | Remedy |
|---|---|---|---|---|
| `DISPATCHED` | `CANCELLED` | source restored | cancel committed the source side, org write failed | re-run `cancelTransfer`: restore is a no-op, then status and event |
| `DISPATCHED` | `DISPATCHED` | receipt `COMPLETED`, `TRANSFER_IN` credited | completion committed the destination, later steps failed | re-run `completeTransfer` as a resume: dispatch flip, status, event |
| `COMPLETED` | `COMPLETED` | receipt `PENDING`, no `TRANSFER_IN` | today's write order commits the dispatch and org status before the credit, and the credit's commit failed | credit via `recordTransferReceipt` (idempotent), then receipt `COMPLETED`; reported for review, not silent |
| `CANCELLED` or `COMPLETED` | any | no matching `ledger_entry_group` for the dispatch | event never published or never posted | see `dlt-across-fiscal-periods.md` (`pending_posting`) |

The third row only exists while `completeTransfer` commits the dispatch and the org status before
the credit. Reordering it (credit and receipt first, org status last) removes the row, but the sweep
should still detect it: old data, and the next flow someone writes in the same shape.

`completeTransfer` accepts a `COMPLETED` order with a `PENDING` receipt, so a user can re-run the
third row by hand; the sweep would automate that click.

## Shape

Same shape as the reconciliation scan in `dlt-across-fiscal-periods.md`: per-domain providers in the
`OrgDataSeeder` style (a bare interface, Spring collecting implementors), because each domain
owns its definition of "consistent". Location-scoped reads run per location through
`LocationService.getAllLocationDtos()` + `SessionContextProvider.initLocation`. It is its own job,
not part of `EventProcessingLogSweeperJob`, and slower: minutes to hours, not every five.

## Open decisions

- Where findings surface: a table the UI can list, a log line, or an alert. A report nobody reads
  is the failure this exists to remove.
- The age threshold, and whether auto-resume ships first or a "needs attention" list that a user
  resolves with the same button that failed.
- Whether a resume needs a system identity: `createdBy`, `receivedBy` and `dispatchedBy` come from
  the session today, and a sweep has no user.

## Later examples

- A `STOCK_ADJUSTMENT` with no ledger group, which blocks its restatement forever.
- A layer reversed more than it was drawn (`NetStockDraw` now throws on it): detect before a user
  hits the block.
