# Purchase Package — Rules & Expectations

This document is the canonical reference for **how a purchase behaves** in
Easy Records. It is intended to be consumed by humans browsing the codebase **and**
by RAG agents that need to answer questions like *"can a fully delivered
purchase be canceled?"* without re-reading every class.

The purchase domain is the supplier-facing twin of `sale/`. It tracks
**what was ordered**, **what has been delivered**, **what has been
canceled**, and **what has been paid** to the supplier. Stock comes IN here
via deliveries, while it goes OUT in the sale package.

If you are about to change behavior inside this package, scan this file
first and update it when the rule changes.

---

## 1. Scope & Public Surface

The purchase domain spans several packages:

```
locations/business/retail/purchase/          — purchase orders & lines
locations/business/retail/delivery/          — deliveries against a purchase
locations/business/retail/supplier_payment/  — payments to the supplier
locations/business/retail/supplier_return/   — returns to the supplier (entity only)
```

The public surface is the `api/` sub-package of each domain. Within `purchase/api/`, `bulk_payment/`, `search/`,
`delivery/` and `payment/` group the bulk payment grid, search, delivery-facing and payment-ceiling classes; the purchase
write services, `PurchaseDataFetcher`, `PurchaseUpdater` and the core DTOs stay directly in `api/`.
Cross-package callers **MUST** use these entry points (enforced by
`ArchitectureTest`, which forbids access to non-`api` classes from
outside the domain). `PurchaseAssembler` lives in the parent package
rather than under `api/` only because nothing outside the purchase
domain needs it — internally all three write services and
`PurchaseDataFetcher` route their responses through it.

| Class                           | Purpose                                                          |
|---------------------------------|------------------------------------------------------------------|
| `PurchaseService`               | Create / update draft, create order, convert draft → order       |
| `PurchaseUpdater`               | Update notes (REST-exposed); patch payment status (intra-domain) |
| `PurchaseCanceller`             | Cancel quantities on existing lines (a `PositiveUserProvidedQuantity`, so never zero or negative) |
| `PurchaseDataFetcher`           | Read purchases (recent list, lookups, info-by-ids)               |
| `PurchaseAssembler`             | Build `PurchaseResponseDto` from entities                        |
| `PurchaseSearchService`         | Filtered/paginated purchase search + aggregate summary           |
| `DeliveryHandlerForPurchase`    | Prepare a delivery context; commit a delivery to lines           |
| `PurchasePaymentCeilingService` | Compute the payable ceiling for a purchase                       |
| `PurchaseDeliveryService`       | Record a delivery (with Kafka event + payment status patch)      |
| `PurchaseDeliveryDataFetcher`   | Read deliveries by purchase/delivery id                          |
| `SupplierPaymentService`        | Record / void supplier payments                                  |
| `PurchasePaymentStatusService`  | Recompute and persist payment status                             |

Direct use of `PurchaseRepository`, `PurchaseEntity`, etc. is reserved for
code inside the purchase package itself.

---

## 2. Lifecycle / Status State Machine

A purchase lives in one of five states (`PurchaseStatus`):

```
                +---------+   confirm/convert    +---------+
   create ----> |  DRAFT  | -------------------> | ORDERED |
                +---------+                      +---------+
                                                      |
                                                      |  any delivery
                                                      v
                                              +---------------------+
                                              | PARTIALLY_DELIVERED |
                                              +---------------------+
                                                      |
                              +-----------------------+----------------------+
                              |                                              |
                              |  delivered + canceled == ordered             |
                              |  AND some quantity was delivered             |
                              v                                              |
                +-----------------+                                          |
                | FULLY_DELIVERED |◄─────────────────────────────────────────+
                +-----------------+

                +---------+    cancel 100% of every line, no delivery    +----------------+
                | ORDERED | ────────────────────────────────────────────►| CANCELED |
                +---------+                                              +----------------+
                                                                              (terminal)
```

Rules:

- A purchase **starts** at `DRAFT` (via `PurchaseService.createDraft`) or
  jumps straight to `ORDERED` (via `PurchaseService.createOrder`).
- A `DRAFT` can be **mutated** freely via `PurchaseService.updateDraft` —
  supplier, notes, dateOrdered, orderedBy, lines added/updated/deleted.
  `updateDraft` (and only `updateDraft`) is gated by `guardIsDraft`; other
  mutation paths **do** exist for non-draft purchases and are intentional:
  `PurchaseUpdater.updateNotes` on any status,
  `PurchaseCanceller.cancel` on `ORDERED` / `PARTIALLY_DELIVERED`,
  delivery flows that advance status to `PARTIALLY_DELIVERED` /
  `FULLY_DELIVERED`, `SupplierPaymentService.recordPayment` /
  `voidPayment` on non-draft purchases, and
  `PurchaseUpdater.updatePaymentStatus` driven internally by the payment
  service.
- A `DRAFT` becomes `ORDERED` only through
  `PurchaseService.convertDraftToOrder`, which requires ≥1 surviving line.
- Once `ORDERED`, deliveries move the purchase to `PARTIALLY_DELIVERED`
  and then to `FULLY_DELIVERED` when no line has a positive remaining storage quantity
  (`storageQuantityDelivered + storageQuantityCanceled ≥` ordered, compared exactly in storage units). The
  status transition is computed inside
  `DeliveryHandlerForPurchase.commitDelivery`.
- `PurchaseCanceller.cancel` recomputes status differently: if every line
  is fully accounted for **and at least one line had a delivery** →
  `FULLY_DELIVERED`. If every line is fully accounted for but **nothing
  was ever delivered** → `CANCELED`. If at least one line has any
  delivery → `PARTIALLY_DELIVERED`. Otherwise the existing status is
  kept. See `PurchaseCanceller.resolvePurchaseStatus`.
- Only `ORDERED` and `PARTIALLY_DELIVERED` accept deliveries
  (`PurchaseValidator.guardCanReceiveDelivery`). `DRAFT` is rejected
  with a "confirm the order first" message, and `FULLY_DELIVERED` /
  `CANCELED` are both terminal.

`PurchaseStatus` is persisted as a 5-char code via `PurchaseStatusConverter`
(`DFT`, `ORD`, `PDL`, `FDL`, `CLD`). Never `@Enumerated`.

### Delivery status

`PurchaseDeliveryStatus`: `PROCESSING` ("P") → `RECEIVED` ("R") / `FAILED`
("F"). A delivery is created in `PROCESSING` and is flipped to `RECEIVED`
**only** when `PurchaseDeliveryInventoryProcessor.handle` successfully
applies it to stock. `FAILED` is reserved for future error handling and is
not currently set by any flow.

The header carries no revision state. A revision is recorded on the delivery's
lines: `purchase_delivery_line.status` is `ACTIVE` or `REVISED`, and a
`stock_revision` row (source type `DELIVERY_LINE`, carrying the line's reference
number) links the stock entry of each `REVISED` line to the stock entry of the sibling line that
replaces it (same delivery), with a free-text `reason`. Only `ACTIVE` lines can be revised, so a
correction chains onto the current line. `PurchaseDeliveryStatus.isAppliedToStock()`
is true for `RECEIVED` only. `PurchaseDeliveryRevisionValidator` holds the
checks (active line, pending delivery quantity, no transferred-out stock, no movement that
cannot be reversed). Each returns a `BlockingProblem` or null; `problemsOf` collects every failing one, and
`PurchaseDeliveryLineReplacer.replace` throws them as one `BlockedChangeException` (see "Blocking problems" in the stock revision README). A replacement quantity of zero passes: the
create-time zero rule lives on `PurchaseDeliveryLineCreateDto`, which revisions do not use.
`PurchaseDeliveryLineReplacer.replace` writes the rows: it flips the revised line to `REVISED` and inserts the sibling
`ACTIVE` line in the same delivery (same purchase line, unit and storage ratio), returning both references. It touches no
stock, ledger or purchase totals. `PurchaseDeliveryRevisionApplier.apply` sets
the purchase line's `storageQuantityDelivered` to the sum of its `ACTIVE` delivery lines (`PurchaseDeliveryDataFetcher.calculateStorageQuantityDelivered`, so a drifted total is corrected) and resolves the status with `PurchaseStatusResolver` (an undelivered
purchase with open lines falls back to `ORDERED`). Every delivered-total sum counts `ACTIVE` lines only, and a reissued `PurchaseDeliveredEvent` carries `ACTIVE` lines only.

---

## 3. Identity: Supplier, OrderedBy, DateOrdered

### supplierId

- A purchase is always tied to **exactly one supplier** (a contact). There
  is no walk-in equivalent — every purchase identifies a supplier.
- `supplierId` is non-null on the entity. `PurchaseService` calls
  `ContactService.requireActiveSupplier` on create (draft and order) and
  whenever an update carries a `supplierId`: the contact must exist, be `ACTIVE` and hold
  `ContactType.SUPPLIER`. An unchanged supplier is not re-checked, so a supplier deactivated
  later does not block edits to its existing purchases.

### orderedById

- Optional on `DRAFT`. Backfilled from `SessionContextProvider.getUserId()`
  on `createOrder` and `convertDraftToOrder` if absent.
- Stored on the purchase; surfaced via `userQualifier.getUserFullName` in
  the response.

### dateOrdered

- Optional on `DRAFT`.
- On `createOrder` and `convertDraftToOrder`, missing `dateOrdered` defaults
  to `DateTimes.Offset.Now.organization()` (org-zoned now).
- Unlike sale's `dateSold`, **no future-date guard** and **no fiscal-period
  guard** is applied at order time. Fiscal-period validation only happens
  on `recordDelivery` and on supplier payments (`recordPayment` /
  `voidPayment`, see below). `recordDelivery` also rejects a future delivery: both checks operate on a
  `LocalDate` derived from the delivery's `OffsetDateTime` at the org timezone
  (`DateTimes.Local.atOrganizationZone(dto.deliveredAt)`), so `deliveredAt` later in the org's today is rejected
  with "Delivery date cannot be in the future" (`DateTimes.Local.requireNotInFuture`).

---

## 4. Purchase Lines

Lines are built on the client until the purchase is saved, so a barcode scan never reaches this package. The client
holds scans while a lookup is in flight and resolves them together through
`GET secured/location-products/scan-for-purchase?barcodeValues=` (`LocationProductBarcodeScanner`), one request and one
query per resolution step however many barcodes it carries. Each distinct barcode is answered on its own: in
`foundProducts` with the product the way `search-for-purchase` lists it, or in `refusedBarcodes` with the resolver's
reason (a malformed barcode, an unregistered one, or a product not active at this location) and `canRegisterBarcode`,
true only for an unregistered barcode the caller may register. A refusal never fails the request, since the lines are
built locally and the found products still apply. The client adds a line, or one more of it, per scan, so a barcode
scanned twice adds two. More than `ScannedBarcodeResolver.MAX_BARCODES_PER_RESOLUTION` distinct barcodes are refused
as a whole.

### Identity & quantities

A `PurchaseLineEntity` belongs to exactly one `PurchaseEntity`. What was ordered is a typed quantity in the line's unit;
what was delivered and canceled are counters in **storage units** (the root of the product's unit group) with no typed
twin, so all three compare exactly:

| Field                           | Meaning                                                                                           |
|---------------------------------|---------------------------------------------------------------------------------------------------|
| `userProvidedQuantityOrdered`   | What the supplier was asked to send, in the line's `unitId`. `numeric(19,4)`.                      |
| `storageUnitsPerUserProvidedUnit`           | The line unit's size in the storage unit, captured when the line is created or its unit changes.   |
| `storageQuantityDelivered`      | Cumulative storage quantity received across all deliveries. `numeric(28,4)`.                      |
| `storageQuantityCanceled`       | Storage quantity the buyer has canceled (will not be received). `numeric(28,4)`.                  |

Derived values (`PurchaseLineEntity`, all `ExactQuantity` in storage units):

- `storageGrossOrderedQty() = userProvidedQuantityOrdered × storageUnitsPerUserProvidedUnit`
- `storageNetOrderedQty() = storageGrossOrderedQty() − storageQuantityCanceled`
- `storagePendingDeliveryQty() = storageNetOrderedQty() − storageQuantityDelivered`
- `getTotalCost()` is `unitCost × storageNetOrderedQty ÷ storageUnitsPerUserProvidedUnit`, rounded once to cents (`Decimals.MoneyScale`, half-up);
  nothing canceled gives `unitCost × userProvidedQuantityOrdered`.

`locationProductId` is `updatable = false` on the entity — once a line is
created the product is fixed. Quantity, cost, and unit can change while
the purchase is in `DRAFT`; only the two storage counters
change after `ORDERED`.

### Per-line invariants

1. `userProvidedQuantityOrdered` carries the unit chosen by the user (`unitId`; wire name `quantityOrdered`). The unit must
   belong to the product's unit group, and `storageUnitsPerUserProvidedUnit` is resolved by
   `LocationProductDataFetcher.getStorageUnitsPerUserProvidedUnit`, which rejects a unit whose root differs from the product's storage
   unit. The REST response (`PurchaseLineResponseDto`) keeps its `quantity*` fields (the counters in the ordered unit,
   for display, so they can lose digits) and adds exact `storageQuantity*` fields and breakdown texts.
2. **`userProvidedQuantityOrdered` must be positive** on create and on every added or updated line, with at most 2 decimals.
   `PurchaseLineCreateDto` and `PurchaseLineUpdateDto` both hold it as a `PositiveUserProvidedQuantity`, so zero or a
   negative fails when the request binds. A line is removed through `linesToRemove` — see Update DTO contract below.
3. **No duplicate products** in the same purchase
   (`PurchaseValidator.guardNoDuplicateProducts`). Checked at create and
   after the merged update set in both `updateDraft` and
   `convertDraftToOrder`.
4. `locationProductId` must be **active**
   (`LocationProductService.guardAllActive`) at create and on every newly
   added line during update.
5. `unitCost` is per the line's `unitId`. The create and update DTOs hold it
   as a `Money`, so a typed cost has at most the money scale
   (2 by default) in decimals and is rejected, never rounded. **Must be
   positive whenever a purchase lands at `ORDERED`**
   (`PurchaseValidator.guardPositiveUnitCosts`, which takes the plain cost
   amounts so it runs against either the DTOs or `PurchaseLineEntity`) — a
   zero-cost line cannot be ordered. Enforced on `createOrder` (against
   `dto.linesToAdd`) and on `convertDraftToOrder` (against the merged
   `resultingLines`, so a zero-cost line left over from the draft blocks
   the conversion too). `createDraft` and `updateDraft` do **not** run
   this guard — a draft may sit with a zero (or as-yet unknown) cost
   while it's being worked on; the check only fires at the moment the
   purchase actually becomes an order.
6. Canceling on a draft is **not** an `update` operation — there is no
   `quantityCanceled` field on `PurchaseLineUpdateDto`. Use
   `PurchaseCanceller.cancel` after the purchase is `ORDERED`.

### Update DTO contract

`PurchaseUpdateDto` is **always partial**:

- `linesToAdd`: new lines (same shape as create). Product must be
  active. Quantity must be strictly positive.
- `linesToUpdate`: existing line ids with new `quantityOrdered` /
  `unitId` / `unitCost`. The quantity must be positive.
- `linesToRemove`: existing line ids to delete; `PurchaseLinesResolver` routes them into `toDelete`.
  **A removal wins over an update of the same line**, as sale session `removals` do: the update is dropped
  and never touches the entity, so a line the buyer edited and then deleted is deleted.
- A line id that is not in the purchase is silently skipped, whether it is updated
  (`existingLinesById[lineDto.id] ?: continue`) or removed. The UI passes server-issued
  GUIDs through, so a "typo" isn't a real failure mode — but be aware
  that a stale id (e.g. a line that was deleted by another tab) simply
  no-ops rather than throwing.
- Updates on a non-draft purchase are blocked by `guardIsDraft`.

`PurchaseLinesResolver.detanglePurchaseLines` produces a single
`LineUpdateResult(toDelete, toUpdate, toCreate, resultingLines)`, and
`PurchaseService.persistLineUpdates` deletes-then-saves in one go.

### "Resulting lines"

After an update, the **resulting line set** is the input to:

- the no-duplicates check,
- the "must have ≥1 line" check on order conversion,
- the response built by the assembler.

---

## 5. Deliveries

Deliveries are the only mechanism by which stock enters the system. They
live in the `delivery/` package and are coordinated through
`PurchaseDeliveryService.recordDelivery`.

### Flow

1. `DateTimes.Local.requireNotInFuture(deliveredDate, "Delivery date")`, then
   `fiscalPeriodService.requireOpenForDate(deliveredDate)` — gating first; stock movement requires an open period.
   The DTO's `deliveredAt` is an `OffsetDateTime`, converted to the `LocalDate` `deliveredDate` at
   the organization's timezone before either check.
2. `deliveryHandlerForPurchase.prepareForDelivery(purchaseId)` — calls
   `PurchaseDataFetcher.lockAndGetPurchase` (acquires the purchase
   advisory lock + loads the entity), runs
   `PurchaseValidator.guardCanReceiveDelivery` (only `ORDERED` and
   `PARTIALLY_DELIVERED` are allowed; `DRAFT`, `FULLY_DELIVERED`, and
   `CANCELED` are rejected), and returns a
   `PurchaseDeliveryContext` (purchase id, supplier id, line dtos).
3. `purchaseDeliveryValidator.validate(dto, context.purchaseLineById)`:
   - Delivery must have at least one line.
   - No duplicate purchase line ids in the delivery payload.
   - Each delivery line points to a real purchase line.
   - Quantity > 0; unit cost > 0.
   - `PurchaseDeliveryValidator.guardWithinRemaining` compares in storage units: the delivery's exact storage quantity
     (typed quantity × the delivery line's own captured `storageUnitsPerUserProvidedUnit`) must not exceed the line's
     `storagePendingDeliveryQty` (ordered − canceled − delivered). One storage unit over is rejected and one under
     leaves the line open.
   - There is **no product-active check** here. Active status is enforced
     only on the purchase-side flows (create / convertDraftToOrder /
     update lines). Once a purchase has been ordered, the supplier is on
     the hook to deliver and we accept their shipment even if the
     product is later deactivated locally.
4. Persist a `PurchaseDeliveryEntity` (status `PROCESSING`) + its
   `PurchaseDeliveryLineEntity` rows.
5. `commitDelivery` adds each delivery line's exact storage quantity to the purchase line's `storageQuantityDelivered`
   and updates the purchase status to `PARTIALLY_DELIVERED` / `FULLY_DELIVERED`. Nothing rounds: 18 single Pieces
   complete a 1-Bale line exactly, and delivering in Cartons against a line in Pieces (or the reverse) is exact.
6. Publish `PurchaseDeliveredEvent`. The synchronous transaction returns
   the response **before** stock is updated.
7. `PurchaseDeliveryInventoryProcessor.handle` (async, separate
   transaction):
   - Records stock movements via `PurchaseDeliveryStockUpdater`. Each `PURCHASE_RECEIVED` movement carries the context
     `Purchase <reference>`, from `PurchaseDeliveredEvent.purchaseReferenceNumber`.
   - Updates `LocationProduct.lastPurchasePrice` from `event.lines.unitCost`, converted to **cost per base unit**:
     `unitCost x size of the product's base unit ÷ storageUnitsPerUserProvidedUnit`, half-up at 4 decimals
     (`LastPurchaseCostUpdateDto.costPerBaseUnit`). A bale delivered at 180 with 18 pieces to the bale stores 10 for a
     piece-based product. When one delivery carries two lines for the same product, the later line wins. Only
     deliveries update it; a delivery line revision does not.
   - Flips the delivery from `PROCESSING` → `RECEIVED`.
8. Payment status is recomputed at the end of `recordDelivery`
   (`purchasePaymentStatusService.patchThenReturnPaymentStatus`).

### Delivery line ↔ purchase line units

Suppliers may deliver in a unit different from the purchase line's `unitId`, as long as it belongs to the product's
unit group. The delivery line stores its typed `userProvidedQuantityDelivered`, its own `unitId` and the
`storageUnitsPerUserProvidedUnit` it captured when recorded (`PurchaseDeliveryService.captureStorageUnitsPerUserProvidedUnit`). The purchase
line keeps only the storage-unit counter, so a later change to a unit's size moves neither a recorded delivery nor the
line's captured ratio.

### Idempotency

- `PurchaseDeliveryInventoryProcessor.shouldProcess` checks the delivery
  is not already applied to stock (`isAppliedToStock()`), so a delivery is never applied twice.
- The DB constraint `add-unique-index-stock-movement-doc-detail-type-product-entry-reason`
  ensures the stock-movement table cannot record the same delivery twice.
- Combined, retries are safe: a retried event either skips (already
  RECEIVED) or no-ops at the stock layer (constraint blocks the duplicate
  row), and the delivery row is then flipped.

---

## 6. Cancellation

Two distinct flavors of "cancel" exist; do not confuse them.

### Line cancellation (`PurchaseCanceller.cancel`)

- Allowed only on `ORDERED` or `PARTIALLY_DELIVERED` purchases
  (`guardCanCancelLines`).
- **Cancellation is absolute, not incremental.** Each
  `PurchaseCancelLinesDto(purchaseLineId, quantityCanceled, unitId?)` *sets* the
  line's `storageQuantityCanceled` — there is no "cancel an additional N" operation. Callers should always send the
  cumulative total they want recorded. The typed quantity is in `unitId`, or the line's ordered unit when absent, so a
  user can cancel an exact remainder in a smaller unit (13 Pieces of a 1-Bale line). `unitId` must be in the product's
  unit group and is not stored; the counter becomes `quantityCanceled × that unit's size in the root`.
- `guardCancelQuantity` rejects a counter that, with `storageQuantityDelivered`, exceeds the ordered storage quantity
  — already-delivered units cannot be canceled. The value replaces the prior counter outright, so reducing a prior
  cancellation is also legal. After 5 Pieces are delivered against a 1-Bale line, canceling 13 Pieces completes the line
  exactly, while canceling 0.72 Bale (default unit) leaves a sliver open.
- After applying cancellations, the purchase status is recomputed by
  `resolvePurchaseStatus`:
  - All lines accounted for (no positive remaining storage quantity) **and at
    least one line had a delivery** → `FULLY_DELIVERED`.
  - All lines accounted for **but nothing was ever delivered** →
    `CANCELED`.
  - Otherwise, if any line has any delivery → `PARTIALLY_DELIVERED`.
  - Otherwise the existing status is kept.
- Payment status is recomputed at the end
  (`patchThenReturnPaymentStatus`).

### Purchase-level `CANCELED`

- A purchase reaches `CANCELED` only via `PurchaseCanceller.cancel`,
  when the caller cancels every uncanceled unit on every line **and no
  delivery has ever been recorded** against the purchase.
- It is **terminal**: `guardCanReceiveDelivery` rejects it, and there
  is no flow that resurrects a `CANCELED` purchase. If a buyer
  changes their mind, the right action is to create a new purchase.
- Do not confuse it with line-level cancellation, which is the mutation
  (the `quantityCanceled` column). `CANCELED` is the *outcome* of
  one specific cancellation pattern; line cancellation is the
  *operation*.

---

## 7. Payments to the Supplier

Payments live in the `supplier_payment` package. Unlike sale payments,
they are **never bundled with the purchase create/update payload** — they
are always recorded post-hoc against an existing purchase.

### Ceiling — *what is the most we should pay this supplier?*

`PurchasePaymentCeilingService.computeCeiling(purchaseId)` answers that
question for a given purchase. It compares two views of value:

| Number           | Formula                                                         | Source                                      |
|------------------|-----------------------------------------------------------------|---------------------------------------------|
| `poTotal`        | Σ over lines: `PurchaseLineEntity.getTotalCost()` (unit cost × expected quantity, rounded once) | The agreed PO price for what still stands.  |
| `deliveredTotal` | Σ over delivery lines: `unitCost × userProvidedQuantityDelivered`           | The actual cost of what has shipped so far. |

The two can differ in two ways:

1. **Different quantities.** A supplier may under- or over-deliver
   against the order.
2. **Different unit costs.** A delivery line records its **own**
   `unitCost`, which may not match the purchase line's price.

The ceiling reconciles those views by stage:

| Stage                                        | Ceiling                        | Why                                                                                                                                              |
|----------------------------------------------|--------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------|
| Nothing delivered yet                        | `poTotal`                      | We've only agreed to the PO — pay no more than what we ordered.                                                                                  |
| Some delivered, more still expected          | `max(poTotal, deliveredTotal)` | Mid-flight: if the supplier over-delivered/over-charged, we owe the higher number; if they undercharged, we still owe the PO. Protect both ways. |
| Fully delivered (every line's remaining ≤ 0) | `deliveredTotal`               | The PO is now historical; what we *actually received* is what we owe.                                                                            |

"Fully delivered" requires `deliveredTotal > 0` AND every line's
no positive `storagePendingDeliveryQty` — i.e. `storageQuantityDelivered + storageQuantityCanceled ≥
` the ordered storage quantity for every line. Once true, the ceiling **locks** to
`deliveredTotal` and the `recordPayment` guard kicks in (see below).

### Record payment (`SupplierPaymentService.recordPayment`)

1. Amount must be `> 0`, and `paymentDate` (org-zoned `LocalDate`) must fall
   in an open fiscal period (`requireOpenForDate`, checked before the
   purchase lock). The ledger posts from this date later and is not the
   guard here.
2. **Delivery-level guard** (only when `dto.deliveryId != null`): the
   sum of payments tagged with that delivery cannot exceed that
   delivery's single-delivery total.
3. **Fully-delivered guard**: when the purchase is fully delivered, the
   running total paid cannot exceed `deliveredTotal`.
4. ⚠ **There is no purchase-level ceiling guard for a purchase that is
   NOT yet fully delivered and where `deliveryId` is null.** A caller
   can over-pay a partially-delivered or ORDERED purchase without
   tripping any throw — the resulting `paymentStatus` will just resolve
   to `OVERPAID`. The `paymentCeiling` returned in `PurchaseResponseDto`
   is informational; only the two cases above are *enforced* server-side.
5. Persist `SupplierPaymentEntity`.
6. Recompute `paymentStatus`:
   - `paid == 0` → `UNPAID`
   - `paid > ceiling` → `OVERPAID`
   - `paid == ceiling` → `FULLY_SETTLED`
   - else → `PARTIALLY_SETTLED`
7. Publish `SupplierPaymentEvent`. The payment method's account code (always
   present) is copied onto the payment as the non-null
   `payment_method_account_code`; void and reissue use that copy, never the
   method's current account.

### Void payment

- Cannot void a payment that is already voided
  (`existsBySupplierPaymentId`).
- Requires an open fiscal period for today (org-zoned) — the void is posted
  to the ledger as of that date.
- Records a `SupplierPaymentVoidEntity`, recomputes the purchase's
  payment status, and emits a void event (again, only if the payment
  had a copied account code).

### Status helpers

`PurchasePaymentStatusService.patchThenReturnPaymentStatus(purchaseId)` is
the **single source of truth** for recomputing a purchase's payment
status. Call it after any flow that changes lines, deliveries, or
payments. `recordDelivery`, `PurchaseCanceller.cancel`,
`PurchaseDeliveryRevisionApplier.apply` and `voidPayment` all do.
A flow that has just built the purchase response passes its `paymentCeiling` as the second argument
(`patchThenReturnPaymentStatus(purchaseId, paymentCeiling)`), which skips reloading the lines and deliveries.

⚠ **`recordPayment` is the one deliberate exception.** It already
fetched the ceiling and `alreadyPaid` for the over-payment guard, so
it inlines `resolvePaymentStatus(alreadyPaid + amount, ceiling)` and
calls `PurchaseUpdater.updatePaymentStatus` directly instead of
re-fetching everything in `patchThenReturnPaymentStatus`. If you add a
new payment-related flow, prefer `patchThenReturnPaymentStatus` unless
you have the same "already fetched, don't re-query" justification.

`PaymentStatus` is shared with the sale domain (same converter on
`PurchaseEntity` and `SaleEntity`) and is persisted as a 5-char code:
`UNPAID` (UNP), `PARTIALLY_SETTLED` (PST), `FULLY_SETTLED` (FST),
`OVERPAID` (OVP).

---

## 8. Persistence & Transactions

- All entry points use `@TransactionalOnLocationSchema` so the schema
  search path is per-location. Read paths (`PurchaseDataFetcher` at the
  class level, `PurchaseDeliveryDataFetcher`, `PurchasePaymentCeilingService`,
  the Kafka handlers' `reissue`, `DeliveryHandlerForPurchase.getDeliveryContext`)
  declare `readOnly = true`. `prepareForDelivery` and `commitDelivery`
  are explicitly **writable** — `prepareForDelivery` acquires the
  advisory lock, `commitDelivery` mutates line totals and purchase
  status.
- `recordDelivery` runs **delivery rows + purchase-line accumulation +
  purchase status** in one transaction. Stock is updated in a **separate
  transaction** by `PurchaseDeliveryInventoryProcessor` after the
  `PurchaseDeliveredEvent` lands.
- Kafka events use `ApplicationEventPublisher` and bind to commit — a
  rolled-back transaction never publishes.
- Audit trail: `PurchaseEntity`, `PurchaseLineEntity`,
  `PurchaseDeliveryEntity`, `PurchaseDeliveryLineEntity`, and
  `SupplierReturnEntity` are `@Audited`. `SupplierPaymentEntity` and
  `SupplierPaymentVoidEntity` are not (immutable rows).

---

## 9. Locking

Every flow that mutates anything keyed to a purchase (header, lines,
deliveries, payments) goes through `PurchaseDataFetcher`, which exposes
two helpers over `EntityAdvisoryLock.acquire(LockNamespaces.PURCHASE, ...)`:

- `lockAndGetPurchase(purchaseId)` — lock + `getReferenceById` for
  flows that immediately mutate the `PurchaseEntity`. Used by
  `PurchaseService.updateDraft`, `PurchaseService.convertDraftToOrder`,
  `PurchaseCanceller.cancel`, and
  `DeliveryHandlerForPurchase.prepareForDelivery` (invoked by
  `PurchaseDeliveryService.recordDelivery`).
- `lockPurchase(purchaseId)` — lock only, no entity load. Used by
  `SupplierPaymentService.recordPayment` / `voidPayment`, which need
  the serialization but mutate `SupplierPaymentEntity` /
  `SupplierPaymentVoidEntity` rather than the purchase header
  directly (`paymentStatus` updates funnel through
  `PurchaseUpdater.updatePaymentStatus`).

Concurrent operations on the same purchase therefore serialize at the
application layer instead of racing on `quantityDelivered` /
`quantityCanceled` / `purchaseStatus` / `paymentStatus` or on the
ceiling-vs-paid-total read used by the payment guards. Don't acquire
the lock manually elsewhere — go through one of these helpers.

Both helpers declare `Propagation.MANDATORY` so they can only run
inside an existing writable transaction. That keeps the lock bound to
the same transaction as the subsequent mutations.

The single-field setters `PurchaseUpdater.updateNotes` and
`PurchaseUpdater.updatePaymentStatus` do **not** acquire the lock
themselves. `updatePaymentStatus` is always invoked from inside one
of the flows above (delivery, cancel, recordPayment, voidPayment), all
of which acquire the lock first. `updateNotes` writes only the notes
column — low contention risk; we accept the lack of locking there.

The DB unique constraint
`add-unique-index-stock-movement-doc-detail-type-product-entry-reason` provides a
second layer of safety inside the async `PurchaseDeliveryInventoryProcessor`
— it guarantees retries can never double-post the same delivery to
stock.

---

## 10. Mapping & DTO Conventions

These rules mirror the project-wide convention in `CLAUDE.md` and `esrc-architecture`,
called out here because the purchase package is a common reference point.

### Entities vs DTOs

- Entities (`PurchaseEntity`, `PurchaseLineEntity`, `PurchaseDeliveryEntity`,
  `PurchaseDeliveryLineEntity`, `SupplierPaymentEntity`) carry only column
  annotations and insert/update restrictions. Tiny helpers live on the
  *line* entities: `PurchaseLineEntity.storageNetOrderedQty` /
  `storagePendingDeliveryQty` / `getTotalCost` and
  `PurchaseDeliveryLineEntity.lineTotal`. The header entities have no
  helper methods.
- Domain DTOs (`PurchaseLineDto`, `PurchaseDeliveryContext`,
  `PurchasePaymentCeilingService.PaymentCeiling`,
  `PurchaseDataFetcher.PurchaseInfo`) abstract DB details and are what
  cross package boundaries.
- API DTOs (`PurchaseCreateDto`, `PurchaseUpdateDto`,
  `PurchaseLine*Dto`, `PurchaseCancelLinesDto`,
  `PurchaseDeliveryCreateDto`, `SupplierPaymentCreateDto`) are request
  shapes.

### Insert flow

`PurchaseMapper.toLineEntities` mirrors the insert flow described in
`CLAUDE.md` — DTO → entity. Generated fields come from
`HasReferenceEntity` / `ImmutableEntity`.

### Update flow

`PurchaseMapper.applyDraftUpdate` uses two patterns depending on the
field:

- `notes`, `dateOrdered`, `orderedById` are `Optional<T>?` — the standard
  three-state convention:
  - `null` = "not provided, leave it alone"
  - `Optional.empty()` = "explicitly clear it"
  - `Optional.of(x)` = "set to x"
- `supplierId` is a plain `UUID?` — only two states: `null` = skip,
  `non-null` = set. Clearing is not legal (the column is non-null), so
  the three-state form would be misleading here.

`convertDraftToOrder` differs again: `dateOrdered` and `orderedById`
are **unconditionally rewritten** on the entity using
`dto.dateOrdered?.orElse(null) ?: DateTimes.Offset.Now.organization()`
(same shape for `orderedById`). The DTO is the source of truth at
convert time — if the user had set `dateOrdered` while the purchase was
in `DRAFT` and then converts without resending it, the previously-stored
draft value is **clobbered** with NOW. This is intentional: convert is
the moment the order is actually placed.

### Reference numbers

Generated by DB sequences via `HasReferenceEntity` (prefix declared in
the table registry). Surfaced via `requiredReference()` once persisted.
Kafka publishers depend on this — never publish an event with a null
reference.

### Serializable

DTOs in `purchase/api/` are `Serializable` (used by remote/RPC layers and
some cache paths). DTOs in `delivery/api/` and `supplier_payment/api/` are
**not**, and neither are sale API DTOs. Match the existing convention of
whichever `api/` package you are adding to.

---

## 11. Kafka & Idempotency

Events produced by this domain:

| Event                          | Trigger                                                          | Handler(s)                           |
|--------------------------------|------------------------------------------------------------------|--------------------------------------|
| `PurchaseDeliveredEvent`       | `PurchaseDeliveryService.recordDelivery`                         | `PurchaseDeliveryInventoryProcessor` |
| `SupplierPaymentRecordedEvent` | `SupplierPaymentService.recordPayment` (if account code present) | accounting/ledger                    |
| `SupplierPaymentVoidedEvent`   | `SupplierPaymentService.voidPayment` (if account code present)   | accounting/ledger                    |

Rules every new processor must follow:

1. Implement `shouldProcess` as a fast existence check on the natural key
   of whatever the processor writes.
2. Back that check with a **unique DB constraint** on the natural key.
   Example: `add-unique-index-stock-movement-doc-detail-type-product-entry-reason`
   blocks duplicate stock movements per (delivery, product).
3. Be re-entrant: a retried event must produce the same end state.
4. Wrap `handle` in `@TransactionalOnLocationSchema`; `shouldProcess` may
   be `readOnly = true`.

Republish path: every Kafka publisher in this domain implements
`EventReissueHandler` so administrative replays
(`DeliveryHandlerForKafka.reissue`, supplier payment handlers' reissue)
rebuild the same payload from the database.

---

## 12. Validation Ordering

When extending these flows, preserve the order:

1. **Pure DTO guards first** (free): no duplicates, has lines, positive
   amounts, etc.
2. **Cheap status guards next** (single FK by id): `guardIsDraft`,
   `guardCanCancelLines`, `prepareForDelivery`.
3. **Single-row lookups** (purchase, supplier).
4. **Bulk fetches** (line list, product summaries, unit conversion
   graph, deliveries) — these are the expensive ones and should run only
   after the above pass.
5. **Cross-line invariants** (remaining quantity, ceiling).
6. **Persist** (entities, status, payment status).
7. **Publish Kafka events** (last, so the transaction is shaped
   correctly).

Add new guards as early as the data they need is in scope.

---

## 13. Common Pitfalls

- **Stock is updated asynchronously.** `recordDelivery` returns success
  before the inventory processor has run. Code that needs stock to
  reflect the delivery cannot rely on synchronous read-back.
- **No product-active guard on delivery.** Active status is checked on
  the purchase-creation side; once ordered, deliveries against an
  inactivated product are still accepted by design (see §5).
- **No fiscal-period guard on order creation.** Only deliveries and supplier
  payments (record and void) enforce fiscal periods. If you need order-time fiscal enforcement, add it
  consciously — there's no precedent in this package.
- **A draft can carry a zero-cost line indefinitely.** `guardPositiveUnitCosts`
  only runs on the two paths that produce an `ORDERED` purchase
  (`createOrder`, `convertDraftToOrder`) — not on `createDraft` /
  `updateDraft`. That's deliberate: cost may genuinely be unknown while
  a draft is still being priced.
- **Forgetting to recompute payment status.** Any flow that changes
  lines, deliveries, or payments must end with
  `purchasePaymentStatusService.patchThenReturnPaymentStatus`. Delivery
  and cancel paths already do; new entry points must too.
- **Mixing PO totals and delivered totals.** Reads that need "what does
  this purchase cost" should always go through
  `PurchasePaymentCeilingService.computeCeiling` rather than summing
  lines or deliveries directly — the rules are non-obvious (see §7).

---

## 14. Quick Reference: Each Public Entry Point

### `PurchaseService.createDraft(PurchaseCreateDto)`
- Rejects duplicate products.
- Requires all products to be active.
- Does **not** enforce "at least one line" — drafts may start with an
  empty `linesToAdd`. When `linesToAdd` is non-empty, every line must
  have a strictly positive `quantityOrdered` (`PositiveUserProvidedQuantity`, checked when the request binds).
- Creates `PurchaseEntity` at `DRAFT`, lines with resolved conversion
  factors.

### `PurchaseService.updateDraft(PurchaseUpdateDto)`
- Loads the purchase via `PurchaseDataFetcher.lockAndGetPurchase` (lock
  + entity in one call).
- Purchase must be `DRAFT`.
- Applies header edits via `applyDraftUpdate`.
- Detangles line changes via `PurchaseLinesResolver` (`linesToRemove` are
  deletes, and win over an update of the same line).
- Rejects duplicate products on the resulting set.

### `PurchaseService.createOrder(PurchaseCreateDto)`
- Requires ≥1 line, all products active, no duplicates, every quantity
  positive, **every unit cost positive** (`guardPositiveUnitCosts`) — a
  zero-cost line cannot be placed as an order.
- Creates `PurchaseEntity` at `ORDERED`, defaulting `dateOrdered` to
  `DateTimes.Offset.Now.organization()` and `orderedById` to
  `SessionContextProvider.getUserId()` when the DTO omits them.

### `PurchaseService.convertDraftToOrder(PurchaseUpdateDto)`
- Loads the purchase via `PurchaseDataFetcher.lockAndGetPurchase`.
- Purchase must be `DRAFT`.
- Applies header + line changes; requires ≥1 surviving line, no
  duplicate products, and **every resulting line's unit cost positive**
  (`guardPositiveUnitCosts` against `resultingLines` — a zero-cost line
  left over from the draft blocks the conversion).
- Backfills `dateOrdered` / `orderedById` if missing.
- Flips status to `ORDERED`.

### `PurchaseCanceller.cancel(purchaseId, lines)`
- Loads the purchase via `PurchaseDataFetcher.lockAndGetPurchase`.
- Purchase must be `ORDERED` or `PARTIALLY_DELIVERED`.
- Sets `quantityCanceled` on each named line (overwrites).
- Recomputes purchase status — can land at `FULLY_DELIVERED`,
  `CANCELED`, `PARTIALLY_DELIVERED`, or leave it unchanged. See
  §6 for the resolution rules.
- Recomputes payment status.

### `PurchaseDeliveryService.recordDelivery(PurchaseDeliveryCreateDto)`
- Rejects a `deliveredAt` that falls on a future org-zone date, and requires an open fiscal period for it.
- `prepareForDelivery` loads via `PurchaseDataFetcher.lockAndGetPurchase`
  (lock taken inside that call).
- Purchase status must be `ORDERED` or `PARTIALLY_DELIVERED`
  (`PurchaseValidator.guardCanReceiveDelivery` — exhaustive `when`, so
  any new status forces an update).
- Each line: positive qty + unit cost; converted qty fits in remaining.
  No product-active check — see §5.
- Persists delivery + lines (status `PROCESSING`), commits to purchase
  lines, publishes `PurchaseDeliveredEvent`, recomputes payment status.
- Stock and `lastPurchasePrice` update asynchronously; delivery row
  flips to `RECEIVED` when the processor succeeds.

### `SupplierPaymentService.recordPayment(SupplierPaymentCreateDto)`
- Locks the purchase via `PurchaseDataFetcher.lockPurchase`.
- Amount must be `> 0`.
- Delivery-level guard when `deliveryId` is set (sum of payments tagged
  with that delivery ≤ that delivery's `lineTotal` sum).
- Fully-delivered guard once `ceiling.isFullyDelivered` (running total
  paid + this amount ≤ `deliveredTotal`).
- Persists `SupplierPaymentEntity`, then **inlines** the status update:
  calls `purchasePaymentStatusService.resolvePaymentStatus(alreadyPaid +
  amount, ceiling)` and `purchaseUpdater.updatePaymentStatus` directly,
  reusing the already-fetched ceiling and total. It does NOT call
  `patchThenReturnPaymentStatus` — see §7 for why this is the one
  exception to that rule.
- `SupplierPaymentMapper.toEntity` takes the method's current account code and
  stores it as the non-null `paymentMethodAccountCode`; the Kafka event is
  always emitted.

### `SupplierPaymentService.voidPayment(SupplierPaymentVoidCreateDto)`
- Locks the purchase via `PurchaseDataFetcher.lockPurchase` (resolved
  from the payment's `purchaseId`).
- Rejects an already-voided payment via
  `supplierPaymentVoidRepository.existsBySupplierPaymentId`.
- Persists `SupplierPaymentVoidEntity` and recomputes the purchase
  payment status via `patchThenReturnPaymentStatus`.
- Kafka void event is always emitted and posts to the payment's copied account code.

### `PurchaseUpdater.updateNotes(id, Optional<String>?)` / `updatePaymentStatus(id, status)`
- Direct field updates by id; no business validation.
- `updateNotes` is REST-exposed via `PurchaseEndpoint`. `updatePaymentStatus`
  is intra-domain — only `PurchasePaymentStatusService` and
  `SupplierPaymentService.recordPayment` call it, and both arrive with the
  purchase lock already held.
- `updateNotes` uses the same `Optional<String>?` partial-update
  convention as `PurchaseUpdateDto`: outer `null` = no-op, empty
  Optional = clear, present Optional = set. The empty/present case is
  funneled through `StringUtils.getValueOrNull` so blank strings
  collapse to null.

### `PurchaseDataFetcher.fetchTop(n?)`
- Defaults to 10; rejects `n > 1000`. Sorted by `createdOn DESC`.
- Note: unlike sale's fetchRecent, **no guard against `n ≤ 0`** — a
  negative limit will reach the page request as-is.

### `PurchaseSearchService.search(PageRequest<PurchaseSearchParameters, String>)` / `.summarize(PurchaseSearchParameters)`
- Read-only, mirrors the `sale_payment` search technique (`purchase/search/` package: aliases,
  parameter names, query builder, filter strategies, native-SQL executors). The keyset cursor is
  the shared `util/queries/KeysetSearchCursor` — sale_payment search uses the same class.
- **List** filters down to a page of `PurchaseEntity` via a native query mapped straight onto the
  entity (`SELECT p.*`), then hands that page to the existing `PurchaseAssembler.buildResponses` —
  no slim row DTO, no second supplier-name lookup, no separate line/delivery fetch. Keyset paged on `created_on DESC, id
  DESC`, or `created_on ASC, id ASC` when `PurchaseSearchFetcher.search` is called with `oldestFirst` (the cursor
  comparison flips with it, and a cursor is only valid with the direction that produced it); cursor is the same opaque
  base64 string as sale payment search.
  Max page size is 200 (vs. 500 for sale payments) — each row carries its lines and deliveries, so
  the payload per row is much heavier.
- **Amount filter** (`minAmount`/`maxAmount`) is the one predicate that isn't a plain column
  compare: it's a `LEFT JOIN LATERAL` to a `purchase_line` subquery, correlated on
  `purchase_id = p.id`, summing `PurchaseLineEntity.getTotalCost()`'s expression in SQL (`unit_cost * (ordered storage quantity −
  storage_quantity_canceled) / storage_units_per_user_provided_unit`, rounded once per line at the money scale, so the SQL total and
  the in-code total agree to the cent) for that one
  purchase — the same figure `PurchaseAssembler` sums into `orderedTotal`. Being `LATERAL` (and
  backed by `idx_purchase_line_purchase_id`) means the planner filters `purchase` first and only sums
  each surviving row's own lines, rather than aggregating the whole `purchase_line` table up front. For
  the **list** query the join is still only added when `minAmount`/`maxAmount` is actually supplied —
  even a per-row indexed lookup is wasted work on every page of an unfiltered call. The **summary**
  queries always include it (and the equivalent `LATERAL` join for `paid_total` against
  `supplier_payment`), since they aggregate `ordered_total`/`totalPaid` regardless of whether the
  caller filtered on amount. It's a `LEFT JOIN` (not `INNER`) so a draft with zero lines still matches —
  but a `purchase_id` with no `purchase_line` rows produces no row at all from the joined subquery, so
  every reference to `ordered_total` (both in the filter's `WHERE` and in the summary's `SUM`) goes
  through `COALESCE(..., 0)` to turn that missing row into a zero total instead of `NULL`.
- **Summary** aggregates the whole filtered set (not a page) via `GROUP BY payment_status` and,
  only when `supplierIds` is non-empty, a second `GROUP BY supplier_id` query — omitted (`null`)
  otherwise, since an unfiltered per-supplier breakdown would be unbounded. Header totals
  (`purchaseCount`/`totalOrdered`/`totalDelivered`/`totalPaid`) are the sum of the `byPaymentStatus` rows in Kotlin,
  not a third query — same trick as `PaymentSearchService`. `totalOutstanding` is
  `totalDelivered - totalPaid` (the delivered basis, matching `PurchaseResponseDto.deliveredTotal`): goods not yet
  delivered are not owed, so an undelivered remainder never shows as outstanding. `totalDelivered` sums ACTIVE
  `purchase_delivery_line` rows only (a third `LATERAL` join, rounded per line at the money scale like
  `PurchaseDeliveryLineEntity.lineTotal()`). A prepaid, not-yet-delivered purchase therefore contributes a negative
  amount to `totalOutstanding`. `totalPaid` always excludes voided
  `supplier_payment` rows (joined via `supplier_payment_void`), same as everywhere else paid amounts
  appear. Both `recordedFrom` and `recordedBefore` are required on list and summary searches and may span
  at most one year (`SearchGuards.guardBoundedRange`), so no query is an unbounded full-table scan. `recordedBefore` is exclusive. Amount filters reject
  negative values; zero is allowed. `purchaseReferenceNumbers` drops null and blank entries first
  (`PurchaseSearchParameters.sanitized`).
- Out of scope by design: no outstanding-amount filter, no payment-method filter, no delivery-date
  filter, no supplier-invoice-number filter, no paid/outstanding fields on the list rows
  (`PurchaseResponseDto` is shared with the detail view).

---

## 15. Where Things Live

| Topic                          | Class(es)                                                                                         |
|--------------------------------|---------------------------------------------------------------------------------------------------|
| State, header                  | `PurchaseEntity`, `PurchaseStatus`, `PurchaseStatusConverter`                                     |
| Lines                          | `PurchaseLineEntity`, `PurchaseLinesResolver`, `PurchaseMapper`                                   |
| Validation                     | `PurchaseValidator`, `PurchaseDeliveryValidator`                                                  |
| Cancellation                   | `PurchaseCanceller`                                                                               |
| Deliveries                     | `delivery/` package (`PurchaseDeliveryService`, `DeliveryHandlerFor*`)                            |
| Stock (async)                  | `PurchaseDeliveryInventoryProcessor`, `PurchaseDeliveryStockUpdater`                              |
| Payments                       | `supplier_payment/` package                                                                       |
| Payment status (single source) | `PurchasePaymentStatusService`                                                                    |
| Payment ceiling                | `PurchasePaymentCeilingService`                                                                   |
| Returns (scaffolding, no svc)  | `supplier_return/SupplierReturnEntity`; repo at `supplier_return/SupplierReturnRepository`        |
| Kafka publish/republish        | `DeliveryHandlerForKafka`, `SupplierPaymentHandlerForKafka`, `SupplierPaymentVoidHandlerForKafka` |
| Read APIs                      | `PurchaseDataFetcher`, `PurchaseAssembler`, `PurchaseDeliveryDataFetcher`                         |
| Search/summary                 | `PurchaseSearchService`, `search/` package (`PurchaseSearchFetcher`, `PurchaseSearchQueryBuilder`)|

Keep this table accurate as the package evolves — it is the entry point
for anyone (or any agent) doing a first-pass investigation.

## Bulk payment

The bulk supplier payment grid belongs to purchase; supplier_payment only supplies
`SupplierPaymentService.recordPaymentsForLockedPurchases` and `SupplierPaymentDataFetcher.getPaidAmountsByPurchaseIds`.
Both calls return a plain list of `PurchaseBulkPaymentResponseDto`, one per purchase, keyed by the purchase `id` and
`referenceNumber` so a client can upsert rows by id. The list carries no totals: a client sums `payable` and
`appliedAmount`, and a row with no `payable` and no `appliedAmount` was skipped. `PurchaseBulkPaymentAssembler` builds
the rows from the purchase entities, the ceilings from `PurchasePaymentCeilingService.computeCeilings` and the paid
totals, with no full `PurchaseResponseDto` assembly; `PurchaseOrdering` holds the oldest-first order and
`PurchasePayableCalculator` (in `api/payment`, beside the ceiling service) the payable rule that
`SupplierPaymentService` also applies.

- `PurchaseBulkPaymentService.loadPayable` (`POST secured/purchases/bulk-payment/search`, body
  `PurchaseBulkPaymentSearchDto`: `supplierId`, `orderedFrom` and `orderedBefore`, both required and at most a year
  apart) lists the supplier's payable purchases oldest first.
  `PayablePurchaseFinder.findPayablePurchases(PurchaseBulkPaymentSearchDto)` runs one `PurchaseSearchFetcher.search` for
  `ORDERED`/`PARTIALLY_DELIVERED`/`FULLY_DELIVERED` purchases that are `UNPAID`/`PARTIALLY_SETTLED`, inside the
  `date_ordered` range. It guards that range itself (`PurchaseSearchValidator.guardValidPayableRange`) because the
  general search's bounded `recordedFrom`/`recordedBefore` requirement does not apply to a supplier-scoped, capped
  query.
- `PurchaseBulkPaymentService.record` (`POST secured/purchases/bulk-payment`) locks every selected purchase in ascending
  `id` order, asks `PurchaseBulkPaymentPlanner` for the allocations, hands them, with the ceilings and paid totals the
  planner already read, to `SupplierPaymentService.recordPaymentsForLockedPurchases` in the one transaction, then
  returns the selected purchases the planner loaded, with nothing re-read (the planner selects those rows once and
  `PurchaseUpdater.updatePaymentStatuses` selects them again in one bulk query): paid totals are the paid totals read
  before plus the new payments, and the payment status comes from the recorded payment, plus `appliedAmount`,
  `supplierPaymentId` and `paymentReferenceNumber` on the rows that were paid.
- The planner rejects, listing the IDs, a purchase that is missing, belongs to another supplier, or is a draft or
  canceled order. Delivery state does not matter.
- Payable is `paymentCeiling` (delivered total once fully delivered, otherwise the larger of PO total and delivered
  total) minus paid, floored at zero (`PurchasePayableCalculator.calculatePayable`). A zero-payable purchase gets no
  payment row; a purchase never reached because the amount ran out is not paid either.
- Order is `created_on`, then `id` (`PurchaseOrdering.OLDEST_FIRST`), the same order the load query returns, so the grid
  is never re-sorted and the allocation follows what the user sees. An amount above the summed payable rejects the batch
  and the message states that total.
- Limits: `loadPayable` returns the first `PayablePurchaseFinder.MAX_PAYABLE_RESULTS` (50) purchases by `created_on`
  ascending (`PurchaseSearchFetcher.search` runs with `oldestFirst`) and never pages, so a client narrows the date range
  to reach later ones; `record` rejects more than `PurchaseBulkPaymentService.MAX_PAID_PURCHASES` (20) selected
  purchases.
