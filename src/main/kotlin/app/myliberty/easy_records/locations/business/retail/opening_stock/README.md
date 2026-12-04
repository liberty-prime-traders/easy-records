# opening_stock

Lets a location declare the starting quantity/cost for a product's stock
when it is first set up in the system. `opening_stock` rows are
**declare-once, immutable** — one row per `locationProductId`
(`uq_opening_stock_location_product_id`), never corrected in place and
never re-declared. A wrong declaration is corrected by a stock revision (below), which leaves the row as the original declaration.

This mirrors `organizations/business/core/opening_balance`'s shape (an
append-only declaration entity that fans out into a Kafka event for
ledger posting), adapted to the fact that a location's stock already has
its own durable ledger — `stock/StockEntryEntity` /
`StockMovementEntity` — so there's no need for opening_stock itself to be
correctable or queried for "current" state; that lives in `stock/` like
every other movement.

## Revising a declaration

A declaration that turns out to be wrong is revised through `stock_revision` (`OpeningStockRevisionInitiator`, see that README):
the layer it created is replaced by one with the corrected quantity, unit and cost, and the sales and stock adjustments that
drew from it are restated. The `opening_stock` row is not touched. Its figures are the original declaration; the current figures are
the current layer's, which `OpeningStockAmountsFetcher` reads through `stock/api/read/CurrentOpeningStockLayerFetcher` (quantity is the
layer's storage size over the movement's unit size, cost is the layer's `batch_cost`). `OpeningStockService.getAll` and the product rollup show
the current figures. A small correction that leaves no consumer to restate is still a revision; the stock adjustment categories are for
stock that really changed, not for a wrong count at set-up.

## Why a separate table at all

`StockEntryEntity`/`StockMovementEntity` already record the quantity and
cost. `OpeningStockEntity` exists alongside them purely to:

- Anchor the "already declared for this product" guard
  (`OpeningStockRepository.findByLocationProductIdIn`, backed by the
  unique constraint) — the one thing `stock/` has no natural row for.
- Carry the declaration's **unit**: `opening_stock` stores `user_provided_quantity`, `unit_id` and
  `storage_units_per_user_provided_qty_unit` (the unit's size in the product's storage unit, captured at declaration, which also rejects a
  unit outside the product's unit group) beside `total_cost`, the declaration's exact line total rounded once to cents.
  A line's `unitCost` may be priced per a different unit than the quantity (`costUnitId`, a cost quoted per carton for stock
  counted in pieces), so it is turned into `total_cost` at declaration (`OpeningStockCosting.totalCostOf`) and neither the cost
  unit nor its size is stored. Storing the total also keeps a ledger reissue stable if a unit's size is edited later. The
  responses carry no quantity, unit or unit cost, only the `breakdown` text and `totalCost` of the current layer.
- Carry its own `HasReferenceEntity` reference number, which becomes both
  `StockEntryEntity.documentReference` (idempotency, with a null `detailReference`: an opening stock has no line
  reference) and the Kafka event's `sourceReferenceNumber` for ledger posting / DLT
  reissue.

## Flow (`OpeningStockService.declareInitialStock`)

1. Guard: non-empty lines, no duplicate products in the request
   (`OpeningStockValidator`).
2. `fiscalPeriodService.requireOpenForDate(DateTimes.Local.Now.organization())`
   — today, org-zoned; there is no historical "as of" date for an initial
   declaration, unlike a purchase delivery's `deliveredAt`.
3. `entityAdvisoryLock.acquire(LockNamespaces.PRODUCT, productIds)` — the
   same namespace `StockAvailabilityValidator` locks before reading a
   balance, so a concurrent sale/delivery/declare on the same product
   serializes here too. This runs **before** the reads below, not after
   — `guardAllActive` and the "already declared" check both need to see
   a state that can't shift under them between the read and the lock.
4. Resolve product labels (`locationProductDataFetcher.findSummaryByIds`,
   `LocationProductSummaryDto.label`) up front — every guard from here on
   reports the human-readable label, not a bare `locationProductId`, in
   its failure message.
5. Quantity (`OpeningStockLineDto` holds it as a `PositiveUserProvidedQuantity`, so positive with at most 2 decimals) / unit cost per line (a `PositiveMoney`, so positive and at most the money scale in decimals, checked when the request binds), then
   `locationProductService.guardAllActive` — same guard used at
   purchase-creation time.
6. Guard none of the requested products already have an `opening_stock`
   row. Two concurrent declarations for one product leave one: the second fails on
   `uq_opening_stock_location_product_id`.
7. Persist the `OpeningStockEntity` rows in one `saveAll` (not a
   per-line `save` in a loop), storing the typed quantity, its unit, the captured
   `storage_units_per_user_provided_qty_unit` and the exact total cost.
8. Call `stock/api/updater/OpeningStockStockUpdater.recordOpeningStock` — the
   only cross-domain call this service makes into `stock/`, since
   `ArchitectureTest` forbids reaching past its `api/` package.
   It persists a `StockEntryEntity` (source `StockItemSource.OPENING_STOCK`)
   + `StockMovementEntity` (`MovementType.OPENING_STOCK`) per line,
   **synchronously, in the same location transaction** — unlike a
   purchase delivery, there's no upstream domain to decouple from and no
   multi-step status machine to protect, so this doesn't need
   `InventoryEventProcessor`'s async hop. The `OpeningStockEntity`'s
   reference number is what ties the two together
   (`StockEntryEntity.documentReference`). The layer's `batch_cost` is the declaration's line total
   (`OpeningStockEntity.totalCost`, rounded once to cents) and its storage quantity is exact.
9. Publish one `OpeningStockDeclaredEvent` per line via
   `OpeningStockHandlerForKafka.publish`; it carries the stored `totalCost` wrapped in `Money.of`, which enforces
   the money scale, non-negativity and the maximum transaction amount, so an oversized total fails inside the
   declaring transaction. Ledger posting still has to be
   async — it crosses into the organization datasource — handled by
   `ledger/processors/OpeningStockAccountingProcessor`
   (`SystemAccount.INVENTORY` debit / `SystemAccount.OPENING_BALANCE_EQUITY`
   credit, `LedgerSourceType.OPENING_STOCK`), the same offsetting account
   `OpeningBalancePostingRequests` uses for org opening balances.

## REST surface

`OpeningStockEndpoint` (`secured/opening-stock`):

- `POST` (body: `lines: [{locationProductId, quantity, quantityUnitId, unitCost, costUnitId?}]`)
  → `OpeningStockService.declareInitialStock`. Response is
  `List<OpeningStockResponseDto>` — `id` (the revise request's `openingStockId`), `referenceNumber`, `locationProductId`,
  `productLabel`, `breakdown` (the current layer's quantity rendered in the product's units), `totalCost` (the current layer's batch cost), `declaredBy`, `declaredAt`.
- `POST bulk` (body: `[{locationProductReferenceNumber, quantity, unitCode, unitCost?, costUnitCode?, defaultSalePrice}]`)
  → `OpeningStockBulkService.bulkDeclareInitialStock`. Same response as `POST`. Resolves each row's product
  reference number (`LocationProductDataFetcher.findIdsByReferenceNumbers`) and unit codes — `unitCode` and the optional
  `costUnitCode` (`UnitValueFetcher`, codes are unique org-wide) — to ids, reporting every row with a blank product
  reference number or unit code (`Missing product reference number`, `Missing unit code`), an unknown product or unit,
  or a repeated product together as `Row N: ...`, then delegates the
  resolved lines to `OpeningStockService.declareInitialStock`. A row with a zero `quantity` declares nothing and only
  sets its price (`unitCost` may be omitted); a positive `quantity` without a `unitCost` is a row error. After the
  declaration succeeds (skipped when every row is zero), writes each row's `defaultSalePrice`
  to its location product via `LocationProductService.updateDefaultSalePrices` (one batched write). Everything runs in one location transaction, so a
  failed declaration leaves no price changed.
- `POST revisions/preview` and `POST revisions` (body: `{openingStockId, quantity, quantityUnitId, unitCost, costUnitId?, reason}`)
  → `OpeningStockRevisionPreviewer.preview` and `OpeningStockRevisionInitiator.initiateOpeningStockRevision`; the second returns the
  declaration with its current figures.
- `GET` → `OpeningStockService.getAll` (all declarations for the current
  location, used by the UI to grey out products that already have an
  opening stock).

Both are thin delegators; all validation/locking/posting logic lives in
`OpeningStockService`.

## Rollup onto `LocationProductResponseDto`

`location_product`'s `LocationProductEnricher` surfaces `openingStockBreakdown` (nullable — absent means never declared) on every
`LocationProductResponseDto`, next to `stockBalanceBreakdown`. The text is the current layer's exact storage quantity rendered in the
product's units, written by `OpeningStockAmountsFetcher.getCurrentByProductId`, so the enricher does no opening stock arithmetic. The same response carries `openingStockId` and `openingStockTotalCost` (the current layer's batch cost) come from the same `OpeningStockAmountsFetcher.getCurrentByProductId` call; `openingStockId` is the id a revise request needs. It
does **not** call `OpeningStockService` to get it — it depends on
`OpeningStockAmountsFetcher`, a separate bean that reads
`OpeningStockRepository.findByLocationProductIdIn`, the current layers and `QuantityBreakdownFactory`, and depends on nothing in
`location_product`. The caller passes each product's base unit id, which the fetcher cannot look up without that dependency.

This split exists to dodge a Spring circular-bean dependency, the exact
trap `organizations/business/core/opening_balance/README.md` describes for
`AccountDataFetcher`/`OpeningBalanceReader`: `OpeningStockService`
depends on `LocationProductService` and `LocationProductDataFetcher` (for
`guardAllActive` and `findSummaryByIds`), and **both of those already
depend on `LocationProductEnricher`** to build their own response DTOs.
If `LocationProductEnricher` depended on `OpeningStockService` too, the
container would have to construct
`OpeningStockService → LocationProductService → LocationProductEnricher
→ OpeningStockService` — a cycle Spring refuses to resolve
(`BeanCurrentlyInCreationException`). `OpeningStockAmountsFetcher` has no
dependency on anything in `location_product`, so `LocationProductEnricher`
can depend on it with no cycle either way.
