# Sale line source trace

**Status:** Parked. Depends on the delivery revision and `sale_line_cogs` work.

---

## What it answers

For a sale line, which stock entries its products came from, and from which document each entry was received. Admin view only.

## How the lookup works

Sale lines have no relation to stock movements. The link is by reference string:

1. Take the sale line's reference number.
2. Find `SALE` stock movements where `detail_reference` equals that number and `document_reference` equals the sale reference.
3. Each movement has a `stock_entry_id`. The entry records the document it came in on (`document_reference`, plus `detail_reference` for delivery lines).
4. Show that document. Entries from a delivery point to the delivery line, and entries from a transfer point to the transfer. Opening stock and count adjustments point to their own documents.

The first version stops at step 4. It does not follow a transfer back to its source delivery.

## Revisions

Movements from a sale that was reconsumed after a delivery revision also match. Keep only movements whose stock entry came from an `ACTIVE` delivery line. `REVISED` rows stay in the trace as history.

Derived at read time. No new storage.

## Open

- Whether to show the history rows, or only the current consumption.
- Whether a transfer entry should link to its dispatch line as a plain reference, without tracing further.
