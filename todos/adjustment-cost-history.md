# Cost history for stock adjustments

**Status:** Parked. Raised while settling chunk 6 (ledger) of the delivery revision work.

---

## Why this exists

`stock_adjustment.total_cost` is the one cost the adjustment held when it was recorded, and the record is immutable. A delivery revision replays the adjustment's draws at new costs and posts the difference as a `STOCK_ADJUSTMENT_RESTATEMENT` ledger group. After that, the ledger and the replayed stock movements carry the restated cost, and the adjustment record and any report built on `total_cost` show the original one.

## Options

- **Read cost from the movements** in the adjustment views and reports. Cheapest, no schema change, and the movements already carry the restated cost.
- **A cost record per adjustment**, the way `sale_line_cogs` holds sale cost (`ACTIVE` and `REPLACED` rows, each with its own reference). The record then answers "what is this adjustment's cost now" and keeps the history.

## Check before choosing

Every consumer of `total_cost` (adjustment list and detail, any expense or P&L report that sums it, and the ledger event built in `StockAdjustmentHandlerForKafka`).
