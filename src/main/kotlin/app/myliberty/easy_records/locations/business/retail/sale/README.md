# Sale Package — Rules & Expectations

This document is the canonical reference for **how a sale behaves** in Easy Records.
It is intended to be consumed by humans browsing the codebase **and** by RAG
agents that need to answer questions like *"can a draft be reassigned to a
walk‑in customer?"* without re‑reading every class.

If you are about to change behavior inside this package, scan this file first
and update it when the rule changes.

---

## 1. Scope & Public Surface

The sale package lives at:

```
locations/business/retail/sale/
locations/business/retail/sale/api/
```

Only the `api/` sub-package is considered the public surface. Other packages
must call into sale through one of these classes:

| Class                       | Purpose                                                                                                  |
|-----------------------------|----------------------------------------------------------------------------------------------------------|
| `DraftSalePersister`        | Persist a sale at `DRAFT` from a `SaleSaveRequest` (called by sale_session)                              |
| `ConfirmedSalePersister`    | Persist a sale at `CONFIRMED` from a `SaleSaveRequest` (FIFO + Kafka)                                    |
| `SaleUpdater`               | Void a sale; update payment status; update notes                                                         |
| `SaleDataFetcher`           | Read sales (recent list, context lookup, header/line snapshots, contact, commit-time draft+version load) |
| `SaleSearchService`         | Filtered/paginated sale search (list + status summary), REST-exposed on `SaleEndpoint`                   |

Creating and confirming a sale is **only** possible via a session — see
`sale_session/README.md`. The persisters are the seams the session layer calls
into; they do not have REST endpoints of their own.

Sellable product lookup (product + per‑product FIFO stock batch previews
for the sale entry screen) lives on the **product** package, not here —
see `location_product/api/LocationProductForSaleDataFetcher` and the
`POST /secured/location-products/search-for-sale` endpoint on
`LocationProductEndpoint`.

Cross‑package callers **MUST** use the `api/` package; direct use of
`SaleRepository`, `SaleEntity`, etc. is reserved for code inside the sale
package itself (enforced by `ArchitectureTest`).

---

## 2. Lifecycle / Status State Machine

A sale lives in one of four states (`SaleStatus`):

```
                +---------+   confirm/convert    +-----------+   void    +--------+
   create ----> |  DRAFT  | -------------------> | CONFIRMED | --------> | VOIDED |
                +---------+                      +-----------+           +--------+
                     |
                     | void on draft
                     v
                +-----------+
                | DISCARDED |   (terminal — never restored)
                +-----------+
```

Rules:

- A sale **starts** at `DRAFT` (via `DraftSalePersister.saveDraft`) or jumps
  straight to `CONFIRMED` (via `ConfirmedSalePersister.confirm`). Both are
  called by `SaleSessionDraftSaver` and `SaleSessionConfirmer` and are **never** invoked by REST
  directly.
- Mutation of a `DRAFT` happens through a sale session — header changes,
  line/adjustment/payment changes, then
  `POST /secured/sale-sessions/{sessionId}/draft` re-persists the existing
  draft. Optimistic version check (`@Version` on `SaleEntity`) rejects
  concurrent saves.
- A `DRAFT` becomes `CONFIRMED` only through
  `ConfirmedSalePersister.confirm`.
- Voiding a `DRAFT` transitions it to `DISCARDED` (reservations are released,
  no stock movement, no Kafka void event — the sale never affected stock).
- Voiding a `CONFIRMED` sale transitions it to `VOIDED` (stock is restored,
  tax entries reversed synchronously in the same transaction — see §7 —
  `SaleVoidEntity` recorded).
- `VOIDED` and `DISCARDED` are terminal. `SaleValidator.guardCanVoid` rejects
  both, and also rejects voiding when there are active (non-voided) payments.
- Voiding a `CONFIRMED` sale also requires `sale.taxTotal != null` — set
  unconditionally (even to zero) by `SaleTaxFinalizer.finalizeTaxForConfirm`
  in the same transaction as confirm. The guard is a defensive backstop:
  tax finalization runs inside the same transaction as confirm, so a
  `CONFIRMED` sale is never observed without it.

`SaleStatus` is persisted as a short code via `SaleStatusConverter`
(`DFT`, `CFM`, `VD`, `DSC`); the `status` column is `length = 5`. Never
`@Enumerated`.

---

## 3. Identity: Contact, SoldBy, DateSold

### contactId

- A sale is always tied to **exactly one contact**. Walk-in sales use
  `SystemContact.WALK_IN.id`.
- A draft can be reassigned via `SaleSessionHeaderHandler.update`, which calls
  `ContactService.requireActiveCustomer` for any non-walk-in contact. There is no
  hard reassignment rule against walk-in for drafts, but **a walk-in must be
  fully paid at confirm time** (`SaleSessionConfirmer.confirm` calls
  `SaleSessionValidator.guardWalkInFullyCovered`).
- The customer cannot change once the sale has a saved payment row, voided or not
  (`SaleSessionValidator.guardContactUnchangedWhilePaid`, called from `SaleSessionHeaderHandler.update`):
  a payment belongs to the customer it was taken from, and a voided one stays on the sale as history.
  Copy the sale to bill another customer. `uiOptions.canChangeContact` carries the rule to the screen.
- For any non-walk-in sale, `ContactService.requireActiveCustomer` must succeed before
  persistence, both when the session starts (`SaleSessionHandler.start`) and when the contact is
  changed: the contact must exist, be `ACTIVE` and hold `ContactType.CUSTOMER`. The check is
  skipped entirely for walk-in (no DB lookup),
  which is why `SystemContact.WALK_IN.id` is not required to exist as a
  regular contact row.

### soldById

- Optional on `DRAFT`. On confirmation, it is auto-filled from
  `SessionContextProvider.getUserId()` if absent.
- Stored on the sale; surfaced via `userQualifier.getUserFullName` in
  responses.

### dateSold

- Optional on `DRAFT`.
- On confirmation, missing `dateSold` defaults to
  `DateTimes.Offset.Now.organization()`.
- A non-null `dateSold` is **guarded against the future** at the org's local
  date (`SaleValidator.guardDateSoldIsNotFuture`) and **must** fall inside a
  fiscal period that is open (`FiscalPeriodService.requireOpenForDate`).
- On `DRAFT` updates, these two guards still fire **when payments are
  included** in the payload — drafts without payments may carry a null or
  out-of-period `dateSold`, but the moment money moves, the fiscal window
  must be valid.
- **All date comparisons use the organization's timezone**, not UTC. Always
  funnel through `DateTimes.Local.atOrganizationZone` /
  `DateTimes.Local.Now.organization`. Never `LocalDate.now()` /
  `ZoneOffset.UTC`.

---

## 4. Sale Lines

### Identity

- A `SaleLineEntity` belongs to exactly one `SaleEntity` (`sale_id`, FK).
- A sale line carries: `locationProductId`, `userProvidedQuantity` (what the cashier typed, in `unitId`), `unitId`,
  `storageUnitsPerUserProvidedUnit` (the line unit's size in the storage unit, captured when the line is created or its unit
  changes), the gross `lineTotal`, and the `defaultSalePrice` it came from (per product base unit, `numeric(28,10)`).
  There is no stored unit price and no base-quantity column.
- **`sale_line.user_provided_quantity` is stored in the line's `unitId`.** The storage quantity is
  `userProvidedQuantity x storageUnitsPerUserProvidedUnit`, exact (`SaleLineEntity.storageQuantity()`, an `ExactQuantity`). That
  figure is what `sale_line_stock_reservation.storage_quantity_reserved` and the FIFO stock requests carry, never the
  sale line itself. The storage unit is the root of the product's unit group (see `util/quantity/README.md`).
- **`lineTotal` is gross of any price override** and is computed by `SaleSessionLine.lineTotal` when the line is added or
  edited in an open session: `defaultSalePrice x userProvidedQuantity x storageUnitsPerUserProvidedUnit ÷ storageUnitsPerBaseUnit`,
  divided once and rounded once to cents (`Decimals.MoneyScale`, half-up). One Bale and 18 Pieces of a product priced 1000.00 per Bale both
  total 1000.00. Amounts (line totals, adjustments, tax) are whole cents so a total can always be settled by a payment; unit prices stay at scale 4. A saved line's total is loaded as stored and never recomputed on load, so confirm reprices nothing.
- The **unit price is derived**, never stored: `ProductLineWithPrice.unitPrice = lineTotal ÷ userProvidedQuantity`, half-up
  to scale 4. The Pieces line above shows 55.5556 per Piece against a total of 1000.00, so a client must never rebuild
  a total from a derived unit price.

### Per-line invariants

1. `quantity` must be **strictly positive**: the line request classes hold it as a `PositiveUserProvidedQuantity`, so a zero or negative
   quantity fails when the request binds.
2. **No duplicate products** in the same sale — guarded on every session
   mutation.
3. `locationProductId` must be **active** (`LocationProductService.guardAllActive`)
   when adding a line to a session. A product deactivated after it has been
   put on the cart does **not** block subsequent draft saves or confirm —
   the line stays valid once it has been accepted.
4. `unitId` must belong to the product's unit group: its root (`UnitConversionGraph.getStorageUnitId`) must equal the
   root of the product's base unit, or `LocationProductDataFetcher.getStorageUnitsPerUserProvidedUnit` rejects it. A Miscellaneous
   product can therefore only use its base unit.
5. `defaultSalePrice` must be set on the product at add time; the session
   line handler rejects with `"Product X has no default sale price"` otherwise.
6. `userProvidedQuantity` is a `PositiveUserProvidedQuantity` on the session line request classes, so it has at most
   `QuantityLimits.MAX_USER_QUANTITY_DECIMAL_PLACES` (2) decimals.

### Sync semantics at commit

`SaleLineSync.sync` synchronises the persisted line set against the
session's line set:

- `existingId == null` → INSERT new line entity, return mapping
  `clientKey → newId`.
- `existingId != null` and present in DB → UPDATE in place.
- Existing line not in incoming set → DELETE (cascade: reservations were
  cleared for the whole sale first).

After sync, fresh reservations are issued for the surviving line set.

---

## 5. Adjustments (Discounts + Surcharges)

Adjustments live in the `sale_adjustment` package. An adjustment is either a
**discount** (`direction = DISCOUNT`, code `DISC`) or a **surcharge**
(`direction = SURCHARGE`, code `SRCH`). The two share the same entity shape,
persistence model, lifecycle, and reconciliation logic.

### Shape

- Either **line-level** (references a `SessionIdentity` of a session line —
  carries through to a `sale_line_id` after commit) or **order-level**
  (no `lineId`).
- `direction`: `DISC` (reduces the receivable) or `SRCH` (adds to the receivable). A client never sends `BOTH`: that value belongs to
  an adjustment *reason* that works either way, and the request rejects it. The system `PRICE_OVERRIDE` reason is not accepted on the add
  request either; it is applied only by changing a line's price.
- `calculationMethod`: `PERCENTAGE` or `UNIT_PRICE_OVERRIDE` (the last only from a price override).
  - `PERCENTAGE` line-level applies to the line's `lineTotal`
    (the stored gross `lineTotal`, before any price override); order-level applies to the sum of all line totals.
    The amount is rounded once to cents (`Decimals.MoneyScale`, half-up). A client sends the adjustment's `percentage`, a
    `Percentage` (0 to 100, at most 2 decimals whatever the currency scale); anything else is rejected when the request
    binds, never rounded. `SaleSessionAdjustmentHandler` stores that percentage as the adjustment's `value`.
  - `UNIT_PRICE_OVERRIDE`: `value` is the unit price the cashier typed, and the amount is `|lineTotal − value × quantity|`
    (`AdjustmentAmountCalculator`, rounded once to cents), recomputed on every save. Only a price override creates one;
    a client cannot add it.
  - A line adjustment's amount is calculated against its own line, found by `ProductLineWithPrice.lineKey` (a saved
    line's id, a session line's identity), never by product; an adjustment whose line is not in the list is refused.
- Every adjustment references an `adjustment_reason_id` (org-schema lookup).
  The session validator validates the reason exists and that
  `AdjustmentReasonService.requireCanApply(reasonId, direction)` succeeds.
- `note` — optional free text. `approvedById` — user reference, stored
  but not yet permission-gated.
- Frozen amounts: `calculatedAmount` is recomputed by the session totals
  calculator after every mutation but only **persisted** to the entity at
  commit.

### Validation

- **Line-level adjustments must reference a session line.**
  `SaleSessionValidator.guardAdjustmentReferences` enforces this on every
  mutation.
- The `AdjustmentReason` must exist and `canApply(reason, direction)`
  must be true — `requireCanApply(reasonId, direction)` overload keeps
  cross-domain `AdjustmentReasonDto` access out of the session layer.
- **Discount ceilings are enforced on every mutation**:
  - Sum of line-level discounts on a single line must not exceed that
    line's `lineTotal`.
  - Sum of order-level discounts must not exceed
    `subtotal − Σ(line-level discounts)`. `subtotal` here is pure
    merchandise value (see §5) — a surcharge is never part of this
    ceiling, so an order-level discount can't be sized against it.
- **Surcharge ceilings are not enforced in phase 1**.

### Sync semantics at commit

Both persisters (`DraftSalePersister.saveDraft`, `ConfirmedSalePersister.confirm`)
call `SaleAdjustmentSyncer.deleteRemoved` before `SaleLineSync.sync`. It returns
the surviving adjustments, which `SaleAdjustmentSyncer.sync` then reconciles
against the incoming input, so the adjustment table is read once per save:

- Existing adjustments not in the incoming set → DELETE, in `deleteRemoved`.
  It runs first because `fk_sale_adjustment_sale_line` would otherwise
  block the sync from deleting a removed line that an adjustment still references.
- Existing adjustments in the incoming set → UPDATE in place:
  `calculatedAmount` and `saleLineId` are recomputed against the
  just-persisted lines so a kept percentage adjustment reflects the
  current subtotal / line total, not the value it was first inserted
  with. All other fields (`value`, `direction`, `calculationMethod`,
  `adjustmentReasonId`, `note`, `approvedById`) remain `updatable = false`
  at the column level and never change after insert.
- New adjustments (`existingId == null`) → INSERT, with `calculatedAmount`
  computed against the persisted lines.

Row IDs are stable across saves — kept adjustments retain their original
id, so the session's `existingId`/`saleAdjustmentIdsByClientKey` mapping
survives any number of draft saves.

### Totals contribution

Adjustments **never modify `sale_line.lineTotal`**. They live as separate
`SaleAdjustmentEntity` rows whose frozen `calculatedAmount` is summed into
**four persisted buckets** on `SaleEntity` (populated by
`SaleTotalsApplier`):

- `lineLevelDiscountTotal  = Σ(direction = DISCOUNT  and saleLineId != null)`
- `orderLevelDiscountTotal = Σ(direction = DISCOUNT  and saleLineId == null)`
- `lineLevelSurchargeTotal = Σ(direction = SURCHARGE and saleLineId != null)`
- `orderLevelSurchargeTotal= Σ(direction = SURCHARGE and saleLineId == null)`

`subtotal` (`SaleTotalsApplier.applyTotals`) is pure merchandise value:

```
subtotal = Σ(line totals)
```

```
taxableAmount()   = displaySubtotal() − discountTotal()
receivableTotal() = taxableAmount() + taxBilled
```

`receivableTotal()` is the one total that means "amount owed" — always,
with no separate method a caller could pick the wrong one of. `taxBilled`
is the only stored tax figure on the sale row used for it; it is zero until
confirm (see §7) and holds the sum of taxes billed separately to the
customer (an inclusive tax or a turnover-tax-style absorbed tax never adds
to it, because the customer never owes it as an extra amount). Before
confirm, `taxBilled` is zero, so `receivableTotal()` is exactly
`taxableAmount()` — the formula does not need two branches.

`subtotal`, the four discount and surcharge buckets and `taxBilled` are
non-null, default zero. `taxTotal` is the exception: it is null on a draft and set by
`SaleTaxFinalizer` in the same transaction as confirm, and `SaleValidator.guardCanVoid` treats null on a
non-draft sale as a stop.

`taxableAmount()` is the pre-tax base — it is what tax is computed from
(§7) and nothing else; a caller that means "amount owed" must never use it.

`displaySubtotal()` — `subtotal + surchargeTotal()` — is the UI-facing
figure: what the customer sees as "subtotal," so a surcharge never looks
like a fee that appears only once the receivable total is shown. It is
computed fresh on every read, never persisted. `SaleSessionTotals` (the
session/draft screen's wire DTO) carries the identical computed
`displaySubtotal` val for the same screen on the draft side. `subtotal`
itself never reflects a surcharge — only `taxableAmount()`,
`receivableTotal()`, and `displaySubtotal()` do.

`SaleAssembler.buildSummary` and `sale/search`'s row mapper both use
`receivableTotal()` (not `displaySubtotal()`) as the input to
`SaleArrears.arrearsTotal` — `SaleSummary` no longer carries `subtotal` or
`grandTotal`; it carries `arrearsTotal` (non-null, computed, may be negative
on an overpaid confirmed sale — never clamped there).

Known gap: the sale **session** (draft/preview screen, §9) still caps
payments against `taxableAmount()`'s session-side equivalent alone — it
does not yet preview `taxBilled` before confirm, so a walk-in sale with an
exclusive or separately-billed tax is not shown its true cap until confirm.
Fixing this needs the session to run a live tax preview (todo).

---

## 6. Stock: Reservations vs FIFO Consumption

Two distinct mechanisms protect inventory:

### Reservations (drafts only)

- `StockReservationEntity` holds **`storage_quantity_reserved`** per sale
  line (always written as `line.storageQuantity()`). Changing a line's unit recaptures its ratio and the next save
  rewrites its reservation from the new figure.
- Every `DraftSalePersister.saveDraft` invocation clears all reservations
  for the sale (`clearBySales`) **before** running `SaleLineSync.sync`, then
  re-issues fresh reservations for the surviving line set. This avoids
  hand-rolled diffing, and the clear-before-sync order is required because
  the FK constraint from `stock_reservation` to the sale line
  would fail when sync deletes a removed line that still has a reservation.
- Reservations are also cleared when:
  - A draft is voided (`SaleUpdater.voidSale` → `DISCARDED` branch).
  - The sale is confirmed (`ConfirmedSalePersister.confirm` clears
    reservations before line sync for the same FK-ordering reason).
- Stock guards run at:
  1. **Add line to session** — `SaleSessionLineHandler.applyLineChanges`
     calls `LocationProductService.guardAllActive` on the addition entries'
     `locationProductId`s (live stock is NOT pre-checked here; it gets
     checked at the next commit).
  2. **Save draft commit** — `SaleValidator.guardSufficientStockForSale` runs
     after reservations were cleared and lines persisted; computes available
     stock excluding *this* sale's reservations, then issues new ones.
  3. **Confirm** — `SaleValidator.guardSufficientStockForSale` runs again
     after line sync (this sale's own reservations were already cleared, so
     it's checking against every other sale's live reservations), then the
     PRODUCT advisory lock is taken again before FIFO consumption. FIFO
     consumption itself still fails fast if a layer cannot fill, as a
     physical-stock backstop.

### FIFO Consumption (confirmation only)

- On confirmation, `SaleStockUpdater.consumeStock` runs FIFO against actual
  stock layers, keyed by `SaleLineStockRequest`.
- The sale reference number is passed as the movement source so audits can
  trace stock out → sale.
- On `VOIDED`, `SaleStockUpdater.restoreStock` reverses the FIFO consumption
  for that reference.
- The layer walk and its reversal live in `FifoStockConsumer`, shared with `StockTransferStockUpdater`; the updaters
  own locking, balance loading and saving.
- `SaleLineStockRequest` carries the line's `userProvidedQuantity`, `unitId` and captured `storageUnitsPerUserProvidedUnit`, and its
  reference number as the movement's `detail_reference` (the sale's reference is the `document_reference`). Each layer a
  sale line consumes gets one `StockMovementEntity` with `storageMovedQuantity` (that layer's exact share, so the rows
  sum to the line's storage quantity) and the **same** `wholeLineQuantityText` (the whole line's typed quantity and unit, frozen as text
  such as "2.5 Bales", never a share). `restoreStock` adds back exactly each layer's net `storageMovedQuantity` and
  `movedCost` (draws minus reversals, so a revised sale is not restored twice), and its reversal movements copy the
  references and the entered quantity. It reads the sale's movements only after taking the product lock.
- Nothing rounds on the way into stock. Stock sufficiency is exact and strict: available must be at least the
  requested storage quantity, with no tolerance, so one storage unit too many is rejected. Insufficient-stock messages
  and the availability shown to a cashier are breakdowns ("1 Bale 8 Pieces"), built from one plan per base unit
  (`QuantityBreakdownFactory`). The session's `quantityOnHand` / `quantityReserved` / `quantityAvailable` keep their wire
  meaning (the product's base unit): they are derived from exact storage figures at response time, on hand and available
  rounded down and reserved rounded up, so the figure shown never exceeds what can be sold. Exact `storageQuantity*`
  fields and breakdown texts ride along.
- `consumeStock` returns a `SaleLineConsumedCost` per sale line: the sum of its movements' `moved_cost`.
  A take leaves the layer holding `Q'` and costs `cost_remaining − round(batch_cost x Q' ÷ batch_size)` in cents, floored at
  zero, so rounding is anchored to the batch's exact proportion and never compounds across takes. The take that empties
  the layer has `Q' = 0` and costs all of its `cost_remaining`, so a layer's takes sum exactly to its `batch_cost`. A void
  restores the exact cost it took, which can leave a layer a cent or so off its target; that gap is bounded by the number of
  out-of-order voids and does not change the layer's total.
  `ConfirmedSalePersister.consumeStockAndRecordCogs` stores the sum in `SaleLineEntity.cogsTotal` and, in the same
  save, writes one `SaleLineCogsEntity` (`sale_line_cogs`, `ACTIVE`) per line, zero-cost
  lines included. A partial unique index allows one `ACTIVE` row per `sale_line_id`; `REPLACED` is the status a restated row
  takes, and no flow writes it yet. Drafts keep `cogsTotal = null` and have no cost row; a void leaves both untouched. The cost record
  is what readers use; the `cogs_total` column is still written until it is dropped.
- A layer stores its totals (`batch_cost`, `cost_remaining`); `StockEntryEntity.unitCost` is a rate per storage unit at
  scale 10 for display and grouping only, and a total is never recovered by multiplying it by a quantity.
- `SaleConfirmedEvent` and `SaleVoidedEvent` carry `cogsTotal`, summed from the persisted lines by
  `SaleDataFetcher.getSaleCogsTotals`, which sums the `ACTIVE` `sale_line_cogs` rows of the sale (no rows counts as zero), so `reissue` reproduces it. Both events hold every
  amount as `Money` and derive `amountOwed` (taxable + tax) and `grossRevenue` (taxable + discount) at construction, so
  a sale whose receivable plus tax exceeds `Decimals.MAXIMUM_TRANSACTION_AMOUNT` fails when the event is published, not
  in the ledger consumer.
  `restoreStock` returns nothing: the void reverses the stored line costs.

### Locking discipline

- `EntityAdvisoryLock.acquire(LockNamespaces.PRODUCT, locationProductIds)` is taken
  independently in three self-contained places, each of which fetches its own
  balances immediately after locking rather than accepting a pre-fetched
  snapshot from a caller: `SaleValidator.guardSufficientStockForSale` (draft
  save and confirm, before validating availability) and
  `SaleStockUpdater.consumeStock` / `restoreStock` (confirm and void, before
  mutating `stock_entry` rows). This means the same product's balance can be
  queried twice within one `confirm()` call (once by the guard, once by
  `consumeStock`) — a deliberate, accepted duplicate, not an oversight: no
  caller should be relied on to lock-then-fetch correctly before calling
  these, the same reasoning that moved `PRODUCT` locking into
  `StockTransferStockUpdater` itself (see `stock_transfer/README.md`
  "Locking") after transfer dispatch/cancel once shipped with no lock at all
  while sale confirm had its own.
- `EntityAdvisoryLock.acquire(LockNamespaces.SALE, saleId)` is acquired by
  `SaleLocker.lockAndGetSale` / `SaleDataFetcher.lockAndGetSaleContext`, which every
  flow that touches an *existing* sale (`voidSale`, `updateNotes`,
  `updatePaymentStatus`, and the CONFIRMED-session payment-record /
  payment-void paths) calls first. `SaleLocker.loadDraftAtVersion`
  (used by `DraftSalePersister` / `ConfirmedSalePersister` when an existing
  draft is being re-persisted) delegates to `lockAndGetSale` under the hood,
  so the commit paths share the same SALE-lock invariant. The optimistic
  `@Version` check inside `loadDraftAtVersion` then catches the long
  session-edit window that the lock can't bridge — see §9.

### Insufficient stock

Both reservation and consumption paths surface insufficient-stock errors
with the **product label** (when available), available qty (stripped zeros),
and requested qty (`SaleValidator.throwIfOverSelling`).

---

## 7. Taxes (synchronous, resolved at confirm/void)

Tax is resolved **in the same location-schema transaction as confirm or
void** — `SaleTaxFinalizer`, called from `ConfirmedSalePersister.confirm`
and `SaleUpdater.voidSale`. There is no async Kafka hop for tax: the
customer never pays against a preview that differs once tax lands, and the
confirmed/voided event always carries tax entries that are already
committed.

1. **Confirm** (`SaleTaxFinalizer.finalizeTaxForConfirm`): resolves active
   `OrgJurisdictionTaxType` rows (status = ACTIVE, `TaxApplicationLevel.TRANSACTION`,
   a `tax_type_trigger` row for `TaxTrigger.SALE` covering the sale date) and the `TaxRate` open on the sale's own `dateSold` (a transaction-level rate carries no tax category,
   so there is no default or item lookup; `TaxRateService.findActiveTransactionRateForDate`)
   (`DateTimes.Local.atOrganizationZone(saleEntity.dateSold)`) — the same
   date `ConfirmedSalePersister.confirm` already opened the fiscal period
   for. A sale can be backdated (`dateSold` in the past is allowed; only
   the future is rejected — see §4), so resolving against `dateSold` rather
   than today is what keeps a sale entered after the fact taxed at the rate
   and posted to the fiscal period that were actually in effect on the day
   it happened, not the day someone got around to confirming it.
   `TaxAmountCalculator.calculate` (organizations/business/core/tax_rate/api)
   resolves one `resolvedTaxableBase` for the whole sale, rounded to cents,
   then every excluded tax is a plain multiply against it. The included
   percentage taxes split exactly what is left of `taxableAmount` after the
   base and the included flat amounts (the last one absorbs the cent
   remainder), so base plus included tax always equals `taxableAmount`. This is what makes
   stacking correct: resolving a single shared base instead of backing each
   included tax out of `taxableAmount` independently. It persists one
   `TaxEntryEntity` per type (`sourceType = SALE`) and sets `sale.taxTotal`
   / `sale.taxBilled` in the same transaction.
2. **Void** (`SaleTaxFinalizer.finalizeTaxForVoids`): copies the persisted
   `SALE` rows, negates `taxableAmount` / `resolvedTaxableBase` / `taxAmount`,
   and writes them back as `sourceType = SALE_VOID` — it never recomputes.
   Unlike confirm, this resolves the fiscal period from the void date (when
   the reversal is discovered/recorded), not the original sale date —
   reversals post to the period they happen in.
3. A rate carries no treatment flags. `TaxTreatmentResolver`
   (organizations/business/core/tax_treatment) returns one of `ON_TOP` (counts toward `taxBilled`), `INCLUDED` (takes part
   in the `resolvedTaxableBase` back-out) or `BUSINESS_PAID` per tax, from the tax type's `tax_type_trigger` row
   (`paid_by`) and the org's `org_default_price_basis` for Sales / OUTPUT on the sale date. A sale can hold payer-paid
   and business-paid taxes together. `TaxEntryEntity` snapshots `paid_by` and `price_basis` (frozen at
   creation, same as `rate`/`calculationMethod`; a void copies them), plus `resolvedTaxableBase` alongside the
   raw `taxableAmount`. It also snapshots `taxTypeName` and
   `jurisdictionName` (via
   `JurisdictionTaxTypeFetcher.getNames`) — a later rename of either on the
   platform side must never rewrite an already-created entry's names, the
   same reason `rate`/`calculationMethod` are frozen rather than joined
   live. `tax_entry/search`'s per-row results and its *summary* both group
   by the frozen name rather than a live lookup — a tax type or
   jurisdiction renamed between two periods shows up as two separate
   fragments in the summary rather than being silently merged under
   today's name — see `TaxEntrySearchService.summarize`.

### Idempotency rules

- The unique constraint `uq_tax_entry_src_ref_type_tax_type`
  (`source_reference_number`, `source_type`, `tax_type_id`) is the only
  guard against a double-write: confirm/void either writes tax entries in
  its one transaction or the whole transaction rolls back.

### Consequences for callers

- `SaleEntity.taxTotal` / `taxBilled` are set by the time `confirm()`
  returns, so `receivableTotal()` already reflects the real amount owed
  from that point on — see §5.
- The ledger (`organizations/business/core/ledger/helpers/SaleTaxLedgerEntriesBuilder`)
  reads the persisted `TaxEntryEntity` rows by `sourceReferenceNumber` and
  branches per entry on both flags to produce the right journal (exclusive
  / inclusive / absorbed-as-expense). That read is the one legitimate
  cross-schema touch in this flow — the ledger posting itself stays
  asynchronous (`accounting-group`) because that is the genuine
  cross-schema write.

---

## 8. Payments

Payments live in the `sale_payment` package; the sale package interacts with
`SalePaymentAppender` (sale_payment/api) at commit time and with
`SalePaymentService.recordPayment` for the CONFIRMED-session short-circuit
(no longer REST-exposed; only `SaleSessionPaymentHandler.add` calls it). Both
paths delegate the actual row insert + Kafka publish to `SalePaymentWriter.write`
— the single place where a payment becomes a DB row — and the status formula
to `PaymentStatusResolver.resolve`.

### Submitted with the commit

`SalePaymentAppender.appendNew` runs **inside the same transaction** as the
sale commit:

- Filters `saleSaveRequest.salePayments` to entries with `existingId == null`
  (persisted payments cannot be removed via session) and forwards them to
  `SalePaymentWriter.write`.
- Returns `(persistedSalePaymentsByClientKey, newPaymentStatus)` so
  `SaleSaveFinalizer` can wire the persisted id **and** the resolved
  `paymentDate` (writer override fills in `now-org` when the session left it
  null) back into the response, and apply the new `paymentStatus` as part of
  its single `saleRepository.save` call.
- Empty payments list → no-op, sale `paymentStatus` left as-is.
- Amount positivity is enforced when the request binds (`PositiveMoney`); the balance ceiling and session
  mutability are enforced upstream by `SaleSessionValidator` (via `SaleSessionDraftSaver` and `SaleSessionConfirmer`) before
  control reaches the appender — see `SaleSessionValidator.guardPaymentsWithinTotal` (delegates to
  `SalePaymentValidator.guardNotExceedingSaleTotal`).
- Status is computed by `PaymentStatusResolver.resolve` (single source of truth
  used by `SalePaymentWriter`, `SalePaymentService.voidPayments`, and the session
  response mapper):
  - `0` → `UNPAID`
  - `paid > total` → `OVERPAID`
  - `paid < total` → `PARTIALLY_SETTLED`
  - else → `FULLY_SETTLED`
- A Kafka `SalePaymentRecordedEvent` is published per write.

### Ceilings

- **At confirm, payments cannot exceed receivable total** — enforced by
  `SaleSessionValidator.guardPaymentsWithinTotal`, called from
  `SaleSessionConfirmer.confirm` before the commit transaction opens.
  **Drafts intentionally permit overpayment** (prepayment is legitimate
  before goods are issued).
- **For walk-in sales, payments must fully cover the total at confirm**
  (`SaleSessionValidator.guardWalkInFullyCovered`, also called from the
  session commit handler).
- At session-mutation time the validator lets payments slide so the user
  can still see what they've staged; both ceilings only apply at confirm.

### Post-confirm payment recording

`SalePaymentService.recordPayment` is **not REST-exposed** — its sole caller is
`SaleSessionPaymentHandler.add` for the CONFIRMED-session short-circuit. It
defaults a missing `paymentDate` to `DateTimes.Offset.Now.organization()` and
**requires an open fiscal period for that date**
(`FiscalPeriodService.requireOpenForDate`, mirroring the confirm-time guard on
`dateSold`) before touching the sale — this closes the gap where a payment
could be recorded synchronously and only fail later when
`SalePaymentRecordedEvent` reached ledger posting. It then runs through
`SaleDataFetcher.lockAndGetSaleContext`, checks `guardOpenForPayment` (only
`CONFIRMED` accepts payments at this layer — `DRAFT` is rejected with "submit
payments with the draft itself"; `VOIDED` and `DISCARDED` are also rejected),
enforces the `amount ≤ saleTotal − alreadyPaid` ceiling
(`guardNotExceedingBalance`), then delegates the actual write to
`SalePaymentWriter.write`. Since this path has no orchestrator above it, it
calls `saleUpdater.updatePaymentStatus` itself with the returned status.

### Voiding payments

- Requires an open fiscal period for today (org-zoned): the void posts to the
  ledger as of that date. `recordPayment` checks the period of `paymentDate`.
- Cannot void a payment whose sale is already `VOIDED`.
- A payment can only be voided once (`guardNotAlreadyVoided`).
- After voiding, the sale's `paymentStatus` is resolved from `salePaymentFetcher.calculatePaidAmount` read before the
  void row is saved, minus the voided payment's amount. `calculatePaidAmount` reads the `active_sale_payment` view, which
  does not see the current transaction's pending inserts, so `SalePaymentWriter.write` likewise resolves from the
  pre-write paid total plus the new amounts and never re-reads it after writing. A re-read would store `UNPAID`, which
  sale search (it reads the stored column) would then show.

---

## 9. Persistence & Transactions

- Every entry point uses `@TransactionalOnLocationSchema` so the schema
  search path is correctly set per location. Read-only flows
  (`SaleDataFetcher.fetchRecent` / `getSaleContactId`, the Kafka handlers'
  `reissue` path) declare `readOnly = true`. The lock-acquiring lookups
  `SaleLocker.lockAndGetSale` / `SaleDataFetcher.lockAndGetSaleContext` and the
  commit-time `SaleLocker.loadDraftAtVersion` are annotated
  `Propagation.MANDATORY` — they must join an already-open writable
  transaction from the caller.
- Sale lines, reservations, discounts, and payments are persisted **in the
  same transaction** as the sale itself. If any guard throws, nothing is
  committed.
- Kafka events are published through `ApplicationEventPublisher` and are
  bound to transaction commit by the messaging infrastructure — events for
  a rolled-back transaction never reach the broker.
- Audit trail: `SaleEntity`, `SaleLineEntity`, and `SaleAdjustmentEntity` are
  `@Audited` (Hibernate Envers). `SaleVoidEntity` and
  `SaleLineStockReservationEntity` are not — they are
  append-only/transient by nature.
- `SaleEntity.version` is `@Version`-managed; the session captures it on
  load and `DraftSalePersister` / `ConfirmedSalePersister` verify it before
  saving.

---

## 10. Mapping & DTO Conventions

General project rules (Insert flow, `Optional<T>?` partial-update
convention, no `@MappingTarget`, entity rules) live in
`.claude/instructions.md`. Sale-package specifics only:

- Entity helpers in this package: `SaleEntity.receivableTotal()`,
  `SaleEntity.taxableAmount()`, `SaleEntity.displaySubtotal()`,
  `SaleLineEntity.storageQuantity()`. No business logic
  beyond these.
- Domain DTOs (`SaleSummary`, `SaleLineDto`) abstract DB
  details and are what cross package boundaries on the read path.
- Save-request DTOs (`SaleSaveRequest`, `SaleLineSaveRequest`, etc.) abstract
  what the session passes into the persisters. They are the only request
  shape the persisters accept.
- Reference numbers are surfaced through `sale.requiredReference()` once
  persisted. The Kafka publishers depend on this — **never publish an
  event with a null reference**.

---

## 11. Kafka & Idempotency

Events produced by this package:

| Event                       | Trigger                                                | Handlers                       |
|-----------------------------|--------------------------------------------------------|--------------------------------|
| `SaleConfirmedEvent`        | `ConfirmedSalePersister.confirm` (tax already written synchronously beforehand) | `SaleConfirmedEventProcessor` (ledger, async) |
| `SaleVoidedEvent`           | `voidSale` (only when CONFIRMED→VOIDED; tax reversal already written synchronously beforehand) | `SaleVoidedEventProcessor` (ledger, async) |
| `SalePaymentRecordedEvent`  | Any payment recorded with the commit or stand-alone    | accounting/external systems    |
| `SalePaymentVoidedEvent`    | `SalePaymentService.voidPayments` (one event per voided payment)  | accounting/external systems    |

A payment method always carries an `accountCode`: it is required when the method is created
or updated. `SalePaymentWriter` copies it onto the payment as the non-null
`payment_method_account_code`, and every later publish, void and reissue uses that copy, never
the method's current account — re-pointing a payment method cannot split a payment and its
reversal across two accounts. `SalePaymentHandlerForKafka.publish` and
`SalePaymentVoidHandlerForKafka.publish` therefore publish for every payment.
`SalePaymentHandlerForKafka.reissue` rebuilds the recorded event from every payment on the sale, voided ones included: the recorded-event processor skips payments already posted, and a voided payment whose original never posted must be posted before its void can.

General Kafka processor rules (`shouldProcess` idempotency check backed by
a unique DB constraint on the natural key, re-entrancy, transactional
boundaries) live in `.claude/instructions.md` under KAFKA. The
sale-package implementation of those rules is:

- Every Kafka publisher in this package also implements
  `EventReissueHandler` so administrative replays
  (`SaleConfirmedHandlerForKafka.reissue`, `SaleVoidHandlerForKafka.reissue`)
  rebuild the same payload from the database.

---

## 12. Validation Ordering (Performance + UX)

`SaleSessionValidator` runs structural validation on every mutation. The
persisters run only **live-state** guards because they race against
real-world change that has happened since the session was populated. When
extending either side, preserve the priority order:

1. **Pure DTO / session-state guards** (free): positive quantities, no
   duplicate products, line refs valid, payment positivity, discount ceilings.
2. **Cheap status guards** (single FK by id): walk-in coverage at confirm,
   payment ceilings at commit.
3. **Single-row lookups** (contact exists, fiscal period open).
4. **Bulk fetches** (product summaries, unit conversion graph, balances,
   reservations).
5. **Stock guards** (advisory lock + balances + reservations).
6. **Persist** (entities, reservations, discounts, payments).
7. **Publish Kafka events** (last, so the transaction is shaped correctly).

The default place to add a new guard is **as early as it can correctly
run** — i.e. as soon as the data it needs is in scope.

---

## 13. Quick Reference: Each Public Entry Point

### `DraftSalePersister.saveDraft(SaleSaveRequest): SaleSaveResult`
- Guards products active.
- Guards fiscal period + future-date only when payments are present.
- For an existing draft: acquires the SALE advisory lock and runs the
  optimistic `SaleEntity.version` check (both via `loadDraftAtVersion`).
- Persists `SaleEntity` at `DRAFT`, syncs lines, clears + re-issues
  reservations (with `guardSufficientStockForSale` in between), syncs
  adjustments, applies totals, then appends new payments.
- A new sale may arrive with `SaleSaveRequest.preAllocatedReferenceNumber`
  (from `SaleReferenceAllocator.allocate()`, the next `seq_sale_reference_number`
  value). It is set on the entity so the reference listener leaves it alone;
  it is refused for an existing sale. A sequence value is never handed back,
  so a rolled-back transaction leaves a gap. The session mapper ignores the
  field; the caller sets it with `copy`. `ConfirmedSalePersister` refuses it, since only a draft is saved
  under a reserved reference.

### `ConfirmedSalePersister.confirm(SaleSaveRequest): SaleSaveResult`
- Walk-in is allowed (and required to be fully paid).
- Requires ≥1 line.
- Defaults `dateSold` to now-org if absent; future-date rejected; fiscal
  period must be open.
- For an existing draft: acquires the SALE advisory lock and runs the
  optimistic `SaleEntity.version` check (both via `loadDraftAtVersion`).
- Clears reservations, syncs lines, guards sufficient stock
  (`guardSufficientStockForSale`, excluding this sale's own now-cleared
  reservations), then runs FIFO consumption.
- Publishes `SaleConfirmedEvent` → taxes finalize asynchronously.

### `SaleUpdater.voidSale(SaleVoidCreateDto)`
- DRAFT → DISCARDED (releases reservations only).
- CONFIRMED → VOIDED (restores stock, writes `SaleVoidEntity`, publishes
  `SaleVoidedEvent`).
- Rejected if already voided/discarded, if active payments exist, or (for a
  CONFIRMED sale) if `sale.taxTotal == null`, which confirm never leaves behind.
- Confirmed-sale void requires the fiscal period **of today** to be open
  (the void itself is the bookable event).
- DB defense-in-depth: `sale_void.sale_id` is `unique = true`, so a second
  void insert for the same sale fails at the constraint even if the
  status guard is somehow bypassed.
- Not REST-exposed directly. The void flow runs through the session:
  `SaleSessionVoider.voidSale` loads the session, requires
  `saleId`, calls this primitive, and then deletes the session
  (`POST /secured/sale-sessions/{sessionId}/void`).

### `SaleUpdater.voidSourcesOfConsolidation(sourceSaleIds, consolidatedSaleReferenceNumber)`
- Locks every source in id order (`SaleLocker.lockAndGetSales`), then:
  DRAFT → DISCARDED; CONFIRMED → VOIDED. Both go through the same batched path as
  `voidSale` with the reason `"Consolidated into <reference>"`
  (`SaleUpdater.consolidationVoidReason`), so every `voidSale` rule applies,
  including "no active payments" and "tax finalization pending". Payments are
  voided by the caller first.
- Batched: one active-payments query for all sources (`SaleValidator.guardCanVoid`), one reservation delete, one
  `saveAll` of the void rows, one fiscal check per distinct void date, one tax-entry lookup and one `createAll`
  (`SaleTaxFinalizer.finalizeTaxForVoids`) and one `saveAll` of the sales. The stock restore stays per sale
  (`SaleStockUpdater.restoreStock`: the FIFO balance carries from one product to the next), and each confirmed sale
  still publishes its own `SaleVoidedEvent`, with the cost totals of all of them read in one grouped query
  (`SaleDataFetcher.getSaleCogsTotals`; a sale with no active cost rows reads as zero). The event stays one per sale
  because the retry log and `SaleVoidHandlerForKafka.reissue` are keyed by a single sale id.

### `SaleUpdater.updateNotes(id, notes)` / `updatePaymentStatus(id, status)`
- Both take the SALE advisory lock via `lockAndGetSale` and then assign
  the field directly; no extra validation, so notes can be written in any
  status, including VOIDED and DISCARDED.
- `updateNotes` is **REST-exposed** (`PUT /secured/sales/{saleId}/notes`
  in `SaleEndpoint`) and is also called by `SaleSessionHeaderHandler` for a
  sale that is not a draft. It returns the post-flush `SaleEntity.version`.
- `updatePaymentStatus` is **intra-domain only** — driven by
  `SalePaymentService` (`recordPayment`, `voidPayments`); not wired to any
  REST endpoint. Returns the post-flush `SaleEntity.version` so callers
  (and the session, via `SalePaymentResponseDto.updatedSaleVersion`) can
  keep their captured version in lockstep with the row.

### `SaleDataFetcher.fetchRecent(n?)`
- Defaults to 10; rejects `n <= 0` and `n > 1000`.
- Sorted by `createdOn DESC`.

### `SaleDataFetcher.getSaleHeader(saleId)` / `getSaleLines(saleId)` / `getSaleLinesBySaleId(saleIds)`
- Used by `SaleSessionLoader` to map an existing draft into a session, and by `SaleSessionCopier` to copy sales.
- `getSaleLinesBySaleId` loads the lines and the product summaries of many sales in one pass and returns a list for
  every requested id (empty when a sale has no lines); `getSaleLines` is the single-id case of it. `SaleLineDto`
  carries the product's `baseUnitId` from that same summary lookup, so callers never query base units separately.
  `SaleAdjustmentFetcher.getAdjustmentsBySaleId` is the matching batch for adjustments. Both batches read their rows
  ordered by creation time, then id, so the order of a sale's lines and adjustments is the same on every read.
- Snapshots are plain data classes in `sale/api/` (`SaleHeaderDto`,
  `SaleLineDto`) — they do not leak `SaleEntity` / `SaleLineEntity` across
  the package boundary.

### Sellable product lookup (now on the product package)
- Lives at `location_product/api/LocationProductForSaleDataFetcher`,
  REST-exposed as `POST /secured/location-products/search-for-sale` on
  `LocationProductEndpoint`.

### `SaleSearchService.search(PageRequest<SaleSearchParameters, String>)` / `.summarize(SaleSearchParameters)`
- Mirrors `sale_payment/search`. Native SQL (not Criteria API), one shared
  `QueryBuilderContext` predicate built by `SaleSearchQueryBuilder.buildPredicate`
  and reused by both the list and the summary query.
- The predicate targets only `sale` columns/expressions — **no joins** — so a
  future filter on a `sale_payment` column cannot be added to it without
  breaking this sharing.
- Keyset cursor is `(created_on, id)` descending, same shape as the payment
  search, even though the grid displays `date_sold` (nullable, backdatable —
  not a safe sort key).
- List query selects from `sale` alone; paid amounts and arrears are resolved
  post-fetch in Kotlin via `salePaymentFetcher.calculatePaidAmounts` and
  `SaleArrears.arrearsTotal`, for the page's ids only.
- Summary query joins payments via `LEFT JOIN LATERAL` (one row per sale) and
  groups by `sale.status`, padded to all four `SaleStatus` entries in the
  service layer. Only `CONFIRMED` sales are owed — see `SaleArrears`.
- `SaleSearchSummaryResponseDto`'s `confirmedReceivableTotal` /
  `confirmedDiscountTotal` are read off the confirmed row, not summed across
  statuses — summing would add voided sales into a "real" total.
- Both `createdFrom` and `createdBefore` are required on list and summary searches and may span at
  most one year (`SaleSearchValidator.guardValidParameters` via `SearchGuards.guardBoundedRange`), so
  every query is time-bounded. Sale payment search applies the same rule to `recordedFrom` and
  `recordedBefore`. `createdBefore` is
  exclusive. Total filters reject negative values; zero is allowed. `saleReferenceNumbers` drops null
  and blank entries first (`SaleSearchParameters.sanitized`).
- REST: `POST /secured/sales/search`, `POST /secured/sales/search/summary` on
  `SaleEndpoint`.

---

## 14. Common Pitfalls

- **Using `taxableAmount()` where "amount owed" is meant.** It is the
  pre-tax base only — use `receivableTotal()` for anything that means what
  the customer actually owes (arrears, payment caps, ledger receivables).
- **Using `LocalDate.now()` / `ZoneOffset.UTC` anywhere in this package.**
  Always go through `DateTimes`. Sales straddle midnight and member orgs
  span many zones.
- **Adding a guard after a bulk fetch.** Move it earlier. The fetch is
  often the expensive part — fail fast.
- **Bypassing the session for line / adjustment edits.** All such edits
  must go through a session — there is no REST surface to mutate a draft
  directly anymore.
- **Forgetting to clear reservations before re-issuing them at commit.**
  `DraftSalePersister` always `clearBySales` first; relying on diff-based
  reservation logic is the leading source of oversell bugs.
- **Publishing Kafka events outside the sale transaction.** Always go
  through `ApplicationEventPublisher` so the event is bound to commit.
- **Kafka publishers bang (`!!`) on `sale.id` and `sale.dateSold`** in
  both `SaleConfirmedHandlerForKafka.publish` and
  `SaleVoidHandlerForKafka.publishVoids`. Confirmation/void paths always
  set `dateSold` before publish, so the assert holds in normal flow.
  Stay aware of the contract when introducing new mutation paths.

---

## 15. Where Things Live

| Topic                     | Class(es)                                                                                                                                                                           |
|---------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| State, header, totals     | `SaleEntity`, `SaleStatus`, `SaleStatusConverter`, `SaleTotalsApplier`                                                                                                              |
| Lines                     | `SaleLineEntity`, `SaleLineMapper`, `SaleLineSync`                                                                                                                                  |
| Validation                | `SaleValidator`                                                                                                                                                                     |
| Save primitives           | `SaleSaveRequest`, `DraftSalePersister`, `ConfirmedSalePersister`, `SaleSaveFinalizer`                                                                                              |
| Stock reservation         | `StockReserver`, `StockReservationEntity`, `StockReservationDtos` (`stock_reservation/` package)                                                                                    |
| Adjustments (disc + srch) | `sale_adjustment/` package (`SaleAdjustmentEntity`, `SaleAdjustmentRepository`, `SaleAdjustmentSyncer`, `SaleAdjustmentFetcher`, `AdjustmentAmountCalculator`)                      |
| Adjustment reasons        | `organizations/business/retail/adjustment_reason/` (org schema lookup; seeded via `AdjustmentReasonSeeder`)                                                                                |
| Payments                  | `sale_payment/` package (`SalePaymentWriter` — shared write primitive; `SalePaymentAppender` — commit-time wrapper)                                                                 |
| Taxes (synchronous)       | `SaleTaxFinalizer`, `organizations/business/core/tax_rate/api/TaxAmountCalculator`, `tax_entry/` package                                                                                 |
| Kafka publish/republish   | `SaleConfirmedHandlerForKafka`, `SaleVoidHandlerForKafka`                                                                                                                           |
| Void                      | `SaleUpdater.voidSale`, `SaleVoidEntity`, `SaleVoidRepository`                                                                                                                      |
| Read APIs                 | `SaleDataFetcher`, `SaleAssembler`                                                                                                                                                  |
| Arrears rule              | `SaleArrears` — shared by `SaleAssembler.buildSummary` and `sale/search`                                                                                                            |
| Search (list + summary)   | `sale/search/` package (`SaleSearchQueryBuilder`, `SaleSearchFetcher`, `SaleSearchExecutor`, `SaleSearchRowMapper`, `SaleSearchMapper`, `SaleSearchValidator`), `SaleSearchService` |
| Per-product sales reports | `reports/product_sales/` package (own README); reads sale tables by SQL, owns no sale state                                                                                          |
| Session orchestration     | `sale_session/` package (see `sale_session/README.md`)                                                                                                                              |

Keep this table accurate as the package evolves — it is the entry point
for anyone (or any agent) doing a first-pass investigation.
