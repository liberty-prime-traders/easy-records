# Void a stock adjustment (decreases only)

**Status:** Parked. Raised while settling chunk 6 (ledger) of the delivery revision work.

---

## Why this exists

A stock adjustment cannot be undone today. The record is immutable and has no void marker. The only correction is another adjustment, and that cannot reverse an internal use adjustment because internal use has no increase direction (`StockAdjustmentCategoryRules.fixedDirection`).

## Scope

- **Decreases** (internal use, and other with direction decrease): voidable. Each took stock from existing layers in FIFO order and recorded the draws as movements. A void restores those draws, as a sale void does, and posts the ledger pair from `ledgerAccounts(category, direction)` swapped (Dr Inventory, Cr the expense account). Reason is metadata and does not change the mechanics.
- **Increases** (opening stock, free goods, other with direction increase): out of scope. They create a layer at a user-supplied cost. Voiding one means removing the layer, and if any of it was consumed the consumers have to be re-covered, which is a delivery revision to zero. Opening stock may also have its own flow.

## Needs

- A void marker on the immutable adjustment record (status or a void row).
- A restore that skips draws on layers of a `REVISED` line, the rule chunk 7 adds for sale void and transfer cancel. Build this beside chunk 7.
- A `StockAdjustmentVoidedEvent`, a ledger source type and processor, and the screen action.

## Not blocked by this

Restating an adjustment's cost after a delivery revision is not a void. It posts as one `STOCK_ADJUSTMENT_RESTATEMENT` ledger group per revision and leaves the adjustment record untouched.
