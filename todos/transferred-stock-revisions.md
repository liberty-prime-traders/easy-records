# Revisions for transferred stock

**Status:** Parked. Revisions are blocked for transferred units until this is built (decision D18 in the revision spec).

---

## Why this exists

A stock transfer spans two location schemas. The destination location's stock entries carry the cost of the transferred units. A revision at the source location can't synchronously restate those entries, because they live in another schema on another connection.

## What to decide

- **Propagation.** After a source revision commits, how does the destination learn about it? Options: an event that drives a destination restatement, or a destination-side revision flow the user triggers.
- **Consistency window.** Between the source commit and the destination restatement, the two locations disagree on cost. Decide whether that window is acceptable and whether the UI shows it.
- **Failure handling.** If the destination restatement fails, the source revision has already committed. Decide the retry and alerting path.
- **Unblocking.** Which states can unblock a revision: units received back, consumed at the destination, or a reversed transfer.

## Current behavior

Revisions are blocked when any stock entry of the delivery line has a `TRANSFER_OUT` movement. Stock still at the source is not affected.
