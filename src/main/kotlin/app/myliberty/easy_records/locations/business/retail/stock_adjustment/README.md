# stock_adjustment

Manual correction of a location product's stock. Every adjustment has a **category** (`StockAdjustmentCategory`,
declared in `stock/api`) that decides its direction, where its unit cost comes from and which ledger accounts it posts
to. The direction is a `StockDirection` (`INCREASE` code `INC`, `DECREASE` code `DEC`), the type stock movement reasons
share; `MovementType.stockAdjustmentFor(direction)` gives the movement type its reason must allow.
`stock_adjustment` rows are **append-only** (`ImmutableEntity`); a wrong adjustment is corrected by a further
adjustment, never edited.

Like `opening_stock`, the row exists next to the real ledger (`stock/StockEntryEntity` / `StockMovementEntity`) to carry
what that ledger has no place for: the typed quantity and unit, the category, the reason, the note and the total cost.
Balances change only through `stock/api/updater/StockAdjustmentStockUpdater`. The category, reason and note are also stored on
every movement the adjustment produces (`StockMovementEntity.category` / `reasonId` / `note`).

## Categories (`StockAdjustmentCategoryRules`)

| Category      | Direction            | Unit cost                         | Debit                                  | Credit                   | Asks for |
|---------------|----------------------|-----------------------------------|----------------------------------------|--------------------------|----------|
| Internal Use  | decrease             | FIFO cost consumed                | `INTERNAL_USE_EXPENSE`                 | `INVENTORY`              | note     |
| Opening Stock | increase             | user-supplied (`unitCost`)        | `INVENTORY`                            | `OPENING_BALANCE_EQUITY` | note     |
| Free Goods    | increase             | user-supplied (`unitCost`)        | `INVENTORY`                            | `FREE_GOODS_RECEIVED`    | note     |
| Other         | user picks           | decrease: FIFO cost consumed; increase: user-supplied (`unitCost`) | decrease `SHRINKAGE_AND_LOSSES`, increase `INVENTORY` | decrease `INVENTORY`, increase `SHRINKAGE_AND_LOSSES` | reason |

The account mapping is hard-coded in `StockAdjustmentCategoryRules.ledgerAccounts`; users cannot configure it. Opening
Stock and Free Goods create their own cost layer, no supplier payable, and are not linked to a purchase order.
`FREE_GOODS_RECEIVED` is an `EXPENSE_CONTRA` under `COST_OF_GOODS`, so profit on free goods is recognised on
receipt, not on sale.

## UI contract (`GET secured/stock-adjustments/categories`)

`StockAdjustmentCategoryDescriptor` per category: `allowedDirections` (one entry means the direction is fixed),
`unitCostDirections` (the directions that need a `unitCost`; for `OTHER` only the increase does, so the UI asks once the direction is chosen), `requiresReason`, `requiresNote`, and `reasons` (only populated when the reason is required; each
carries the directions it allows). The UI renders its form from this and holds no category rules of its own.

## Request (`StockAdjustmentCreateDto`)

`locationProductId`, `category`, `direction` (only for `OTHER`; a fixed-direction category rejects a mismatch),
`quantity` (a `PositiveUserProvidedQuantity`, so positive and at most `QuantityLimits.MAX_USER_QUANTITY_DECIMAL_PLACES` decimals, and
the unit conversion is always exact and nothing is rounded), `unitId`, `stockMovementReasonId`, `note`, `unitCost`.
`unitCost` is per the request's `unitId`, the same unit as `quantity`, as on a purchase line.

`StockAdjustmentValidator` enforces per category: note required except for `OTHER`; reason required for and only
accepted by `OTHER`; `unitCost` (a `PositiveMoney`) required for any increase (Opening Stock, Free Goods, `OTHER` increase) and rejected on a decrease.
The reason is a **stock movement reason** (`StockMovementReasonService.guardReason` with the direction's
`MovementType`), not an `adjustment_reason`: those are discount/surcharge reasons for sales. Reasons are labels with no
ledger account; every `OTHER` reason posts to `SHRINKAGE_AND_LOSSES`.

## Flow (`StockAdjustmentService.adjust`)

1. `StockAdjustmentValidator.guardCategoryRequest` resolves the direction.
2. `fiscalPeriodService.requireOpenForDate(today)`, product advisory lock, `guardAllActive`, and `guardReason` for
   `OTHER` only.
3. Convert once: `getStorageUnitsPerUserProvidedUnit` (rejects a unit outside the product's group), then
   `ExactQuantity.ofStorageFromUserProvided`. That exact value is persisted and passed to the stock updater.
4. The service generates the adjustment's own reference number up front (`ReferenceNumberGenerator`); it becomes the
   entity's `referenceNumber` and the stock layer / movements' `documentReference`. It is generated early because the
   row is immutable and its `totalCost` is only known after the stock change.
5. Increase: `totalCost` is the supplied `unitCost × quantity` for every category. No cost is inferred from existing
   layers: layers differ in source and price, so any one of them would misprice the increase. `increaseStock` creates one new FIFO layer (`StockItemSource.STOCK_ADJUSTMENT`,
   `MovementType.STOCK_ADJUSTMENT_INCREASE`).
6. Decrease: `decreaseStock` rejects when available (on hand minus reserved) is short (`StockAvailabilityValidator`),
   then consumes through `FifoStockConsumer` / `FifoTakePlanner`. The consumed cost (`StockAdjustmentConsumedCost`) is
   the row's `totalCost`.
7. Save the `StockAdjustmentEntity` with its `quantityText`, then its active `stock_adjustment_cost` row, then
   `StockAdjustmentHandlerForKafka.publish`.

New layers use `priority = 0`, like `PurchaseDeliveryStockUpdater` and `OpeningStockStockUpdater`; FIFO then orders by
creation time.

## Frozen quantity text and cost rows

- `quantity_text` (required) is the typed quantity in its own unit ("2.5 Bales"), rendered once by the product's
  `QuantityBreakdown` when the adjustment is saved, so it keeps the units as the user saw them. The response returns it as
  `quantityText` and the grid shows it. The column is created `NOT NULL` with the table; rows that predate it carry the text
  frozen on their first movement.
- `stock_adjustment_cost` holds the adjustment's cost as a history: one `ACTIVE` row, written with the adjustment, and a
  `REPLACED` row for each earlier value. `StockAdjustmentCostRestater` flips the active row and inserts the restated one
  when a stock revision replays the adjustment. The response's `totalCost` is the active row's cost.
- `stock_adjustment.total_cost` is the cost at posting time. The ledger reissue posts it, because a restatement posts its
  own difference.
- `stock_adjustment_cost` is a separate table from `sale_line_cogs`: each has its own parent key and foreign key, its own
  partial unique index on active rows and its own readers, and a shared table would trade those for a type column.

## Ledger posting

`StockAdjustmentRecordedEvent` is published on commit and carries the debit and credit account codes resolved from the
category and direction. `StockAdjustmentAccountingProcessor` posts them under `LedgerSourceType.STOCK_ADJUSTMENT`,
idempotent on the adjustment's reference number. A zero-cost adjustment publishes nothing. `totalCost` travels as
`Money`, so a total above the ceiling fails at publish, inside the adjustment's transaction.

## Search (`StockAdjustmentSearchService`)

`POST secured/stock-adjustments/search` takes a `PageRequest<StockAdjustmentSearchParameters, String>` and returns a
`PageResponse<StockAdjustmentResponseDto, String>`, newest first, keyset-paged on `(created_on, id)`; page size 1..200.
Same shape as the purchase search (`search/` holds the query builder, fetcher, validator and list executor).
`idx_stock_adjustment_created_on_id` backs the date filter and the keyset order.

Parameters, all combined with AND; an empty list adds no filter:

- `adjustedFrom` (required): `created_on >=`.
- `adjustedBefore` (required): `created_on <`. The pair may span at most one year (`SearchGuards.guardBoundedRange`).
- `locationProductIds`: at most 100.
- `categories`: `StockAdjustmentCategory` values.
- `adjustedByIds`: matched on `created_by_id`, at most 100.

`StockAdjustmentDataFetcher` (`api/`) owns reads: the paged `search` and the response row (`buildResponse`, also used by
`adjust`), so the active cost, product label and adjusted-by name come from one place. `StockAdjustmentSearchService`
only validates the parameters and page size; the fetcher decodes the cursor and holds the read-only transaction.

## REST surface

`StockAdjustmentEndpoint` (`secured/stock-adjustments`): `POST` → `adjust`, `POST search` → `search`,
`GET categories` → `getCategoryDescriptors`. All are thin delegators.
