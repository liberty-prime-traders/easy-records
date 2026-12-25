# Purchase Session Package - Rules & Expectations

A purchase session is a server-side draft of a purchase order. The browser keeps
only what the buyer can see: every header edit, line edit and barcode scan is
sent to these endpoints and stored in Redis until the purchase is saved as a
draft or placed as an order.

The legacy purchase endpoints keep serving confirmed orders and the purchase
operations outside order building: deliveries, supplier payments and expenses.
Purchase sessions cover building a draft only. Removing this package and its
endpoint restores the previous purchase flow without a data migration.

---

## 1. Public Surface

```
locations/business/retail/purchase_session/
locations/business/retail/purchase_session/api/
locations/business/retail/purchase_activity/
locations/rest/endpoints/retail/PurchaseSessionEndpoint.kt
```

| Subpackage    | Holds                                                                                   |
| ------------- | --------------------------------------------------------------------------------------- |
| `api/model`   | `PurchaseSession`, header, lines, `PurchaseSessionLineIdentity`, `PurchaseDraftSignature` |
| `api/dto`     | Request and response DTOs                                                               |
| `api/handler` | Start/load/list/abandon, header update, line changes                                   |
| `api/commit`  | `PurchaseSessionCommitter`, `PurchaseSessionDraftSaver`, `PurchaseSessionOrderPlacer`   |

Purchase line identity is `PurchaseSessionLineIdentity` in
`purchase_session/api/model`, so purchase sessions have no dependency on
`sale_session` types.

Handlers:

| Class                            | Purpose                                                    |
| -------------------------------- | ---------------------------------------------------------- |
| `PurchaseSessionHandler`         | `start`, `acquireSession`, list unsaved sessions, abandon  |
| `PurchaseSessionHeaderHandler`   | Change supplier, notes, `dateOrdered`, `orderedById`       |
| `PurchaseSessionLineHandler`     | Add, update, remove lines; fold barcode scans              |
| `PurchaseSessionDraftSaver`      | `saveDraft`                                                |
| `PurchaseSessionOrderPlacer`     | `placeOrder`                                               |
| `PurchaseSessionActivityReader`  | `GET /{sessionId}/activity`                                |

Internal collaborators:

- `PurchaseSessionStore` - `PurchaseSessionRedisStore` (default,
  `!no-redis`) or `PurchaseSessionInMemoryStore` (`no-redis`)
- `PurchaseSessionLock` - `PurchaseSessionRedisLock` (default) or
  `PurchaseSessionInMemoryLock` (`no-redis`)
- `PurchaseSessionBuilder` / `PurchaseSessionLoader` - mint a session from a
  supplier, copy one from an existing purchase, or rehydrate one from an
  existing DRAFT purchase
- `PurchaseSessionCopier` - copies an existing purchase into a new unsaved
  session with fresh transient line identities
- `PurchaseSessionValidator` - structural guards and the save/order readiness
  checks (active products); refusals are typed `PurchaseFailure` values from
  `purchase_activity/api`
- `PurchaseSessionUiOptionsBuilder` - builds the capability flags and blockers
  shown by the client
- `PurchaseSessionCommitter` - locks the linked purchase, checks drift, persists
  a draft or order and writes its activity row in one transaction
- `PurchaseSessionDraftRecovery` - rebuilds a session from a committed draft (or
  refuses a duplicate order) when the Redis write failed after the commit
- `PurchaseSessionActivityAspect` / `api/PurchaseSessionFailureRecorder` -
  record failed mutations and unreadable request bodies against the session's
  activity log
- `PurchaseSessionLineChangeContextBuilder` / `PurchaseSessionLineChangeApplier`
  - resolve product/unit context, then apply additions, updates and removals
- `PurchaseSessionBarcodeLineFolder` - turns scans into line additions/updates
- `PurchaseSessionPersister` - maps the session to
  `PurchaseCreateDto` / `PurchaseUpdateDto` and calls `PurchaseService`
- `PurchaseSessionSaveResultApplier` - folds the persisted purchase back into
  the session and records its new draft signature
- `PurchaseDraftSignature` (`api/model`) - normalised snapshot of the persisted
  draft header and lines (decimals drop trailing zeros, dates keep whole seconds)
- `PurchaseDraftDriftGuard` - refuses to save a linked session when the draft
  changed outside it since the session loaded or last saved it
- `PurchaseSessionAssembler` - builds responses and summaries (product active
  flags, batched user names, active-user warning)
- `PurchaseSessionUpdateFinalizer` - validate -> allocate session ref -> save
  store -> record activity -> build response

Architectural boundary:

```
purchase_session/ -> may call purchase/api/, location_product/api/,
                     contact/api/, module/api/, and purchase_activity/api/
purchase/         -> knows nothing about purchase_session or purchase_activity
```

`PurchaseDraftSnapshotFetcher` (`purchase/api`) is the read-only entry point
used to load an existing draft. `PurchaseLineResponseDto` includes
`storageUnitsPerUserProvidedUnit` so a saved session can be rebuilt exactly
without another database read. `purchase_activity` is a separate audit subsystem
under the purchase domain; it has no dependency on `purchase_session`, and
`purchase_session` only calls its public API.

---

## 2. Lifecycle

```
[New purchase]   POST /secured/purchase-sessions { supplierId }
[Copy purchase]  POST /secured/purchase-sessions { copyFromPurchaseId }
[Edit draft]     POST /secured/purchase-sessions { purchaseId }
                         |
                         v
        +------> session in Redis (TTL 2h) ------+
        |  Every mutation:                       |
        |    1. load session                     |
        |    2. apply the request's delta        |
        |    3. validate                         |
        |    4. save session                     |
        +----------------------------------------+
                         |
          +--------------+---------------+
          |                              |
   POST {id}/draft                POST {id}/order
   (create or update              (create order or
    the DRAFT, keeps               convert the
    the session)                   DRAFT to ORDERED,
                                   then drops it)

   DELETE /unsaved/{id} -> drop session, no DB writes
```

- A new session starts with `purchaseId = null` and status `DRAFT`.
- A session opened from a purchase **must** be a `DRAFT`; any other status is
  rejected by `PurchaseSessionLoader`.
- A copied session keeps the source supplier, notes and line costs, clears the
  order date, ordered-by user and all persisted identities, and has no
  `purchaseId`, so its first save creates a new purchase. Any existing purchase
  status can be copied.
- Every accepted mutation records an activity row; errors are recorded as failed
  activity rows with the action that was attempted.
- `start` is one-session-per-draft: if a session is already open for the
  purchase, it returns that session instead of creating a second one. That
  short-circuit is passive (it does not bump `lastAccessed*`), so the caller
  receives the active-user warning when someone else recently touched it.
- `saveDraft` leaves the session open. Only `order` and `abandon` end it.
- `abandon` is idempotent: deleting an unknown/expired session returns
  `200 OK` without touching anything else.
- Sessions are per location. The `locationId` is stamped from the session
  context; all reads and writes run in that location's schema, and every
  handler refuses a session whose `locationId` differs from the request's
  location. `locationId` is internal and is not returned in the response.

---

## 3. Endpoints

All routes are under `/secured/purchase-sessions` and require the location to
hold `Module.INVENTORY_MANAGEMENT` (`@RequiresModule` at class level).

| Method | Path                      | Body / query                                                     | Result                                                                 |
| ------ | ------------------------- | ---------------------------------------------------------------- | ---------------------------------------------------------------------- |
| POST   | `/`                       | `{ supplierId }`, `{ purchaseId }` or `{ copyFromPurchaseId }`   | `PurchaseSessionResponseDto`                                           |
| GET    | `/{sessionId}`            | -                                                                | `PurchaseSessionResponseDto`                                           |
| GET    | `/{sessionId}/activity`   | `?limit=200` (1..500)                                            | `List<PurchaseActivityEntry>`, newest first                            |
| GET    | `/unsaved?mineOnly=false` | -                                                                | `List<PurchaseSessionSummaryDto>`                                      |
| PUT    | `/{sessionId}/header`     | `PurchaseSessionHeaderUpdateDto`                                 | `PurchaseSessionResponseDto`                                           |
| PUT    | `/{sessionId}/lines`      | `PurchaseSessionLineRequestDto`                                  | `PurchaseSessionResponseDto`                                           |
| POST   | `/{sessionId}/draft`      | -                                                                | `PurchaseSessionResponseDto`                                           |
| POST   | `/{sessionId}/order`      | -                                                                | `PurchaseSessionResponseDto` (status `ORDERED`, session closed)        |
| DELETE | `/unsaved/{sessionId}`    | -                                                                | `200 OK` (also when the session is already gone)                       |

`/unsaved` lists only existing sessions with no `purchaseId`; `mineOnly=true`
narrows that to sessions this user started. Sessions opened from a saved draft
are listed through the normal purchase search, not here.

`/unsaved` is passive: it only projects session data and never starts, loads,
updates, or creates a session. Opening a saved draft starts a session for that
single purchase only; a session never holds multiple purchases.

Response shape:

- `id` is the session id, matching the sale session response.
- `header` groups the purchase header fields (`supplierId`, `supplierName`,
  `notes`, `dateOrdered`, `orderedById`, `orderedBy`).
- `createdBy` and `lastAccessedBy` are display names; internal user ids and
  `createdAt` stay on the session.
- `lines` each echo their full `identity` (`id` or `transientId`) like sale
  session lines, plus `productActive`.
- `uiOptions` carries the capabilities and blockers:
  - `canAddLines`, `canEditLines`, `canChangeSupplier`, `canSaveDraft`,
    `canPlaceOrder` - true only while the session's purchase is mutable (`DRAFT`)
  - `canCopyPurchase` - true when the session is linked to a purchase
  - `saveDraftBlockers` - inactive products blocking a draft save
  - `placeOrderBlockers` - missing lines, non-positive line costs and inactive
    products blocking an order
  - `showActiveUserWarning` - true when another user last accessed the session
    within five minutes

Summaries carry `id`, display names `createdBy`/`lastAccessedBy`, timestamps,
`supplierId`, `supplierName`, `lineCount`, and `orderedTotal`.

Activity entries carry `action`, `outcome`, optional
`failureCode`/`failureMessage`/`details`, `createdOn`, and the user's id and
name. `GET /{sessionId}/activity` returns rows for the session and its linked
purchase from one query, newest first, clamped to `1..500` (default `200`);
creator names are loaded in one batch. After a session is ordered, discarded or
expires, the endpoint still returns rows recorded under that session id; it
returns the expired-purchase refusal only when no rows exist.

Request shapes:

```jsonc
// PUT /{sessionId}/header
{
  "supplierId": "uuid",          // optional; must be an active supplier
  "notes": "text",               // Optional<String>: omit = unchanged,
                                 //                        null = clear
  "dateOrdered": "2026-12-12T10:00:00Z",
  "orderedById": "uuid"
}

// PUT /{sessionId}/lines
{
  "additions": [
    {
      "locationProductId": "uuid",
      "userProvidedQuantityOrdered": 3,
      "unitId": "uuid",          // optional; defaults to the base unit
      "unitCost": 10.50          // optional; defaults to 0.00
    }
  ],
  "updates": [
    {
      "identity": { "id": "uuid" },
      "userProvidedQuantityOrdered": 5,
      "unitId": "uuid",
      "unitCost": 10.50
    }
  ],
  "removals": [ { "id": "uuid" } ],
  "barcodesToAddOrIncrement": ["4006381333931"],
  "scanBatchId": "uuid"          // client-minted, optional
}
```

Request and response line quantities use `userProvidedQuantityOrdered` with no
wire alias. Line identities use `PurchaseSessionLineIdentity`, which carries
exactly one of `id` (saved line) or `transientId` (session-only line). The
response returns that full identity object so the client can target a line
without guessing which side owns it.

---

## 4. Storage

```
purchase-session:{sessionId}                               -> JSON PurchaseSession (TTL 2h)
purchase-session:by-purchase:{purchaseId}                  -> sessionId (TTL 2h, once linked)
purchase-session:open:{locationId}                         -> SET of open session ids
purchase-session:open:{locationId}:user:{createdById}      -> SET of that user's open ids
purchase-session:lock:{sessionId}                          -> lock token
```

`PurchaseSessionRedisStore` writes the session, the by-purchase lookup and both
location/user indexes together in one Lua script on every save and removes them
together on delete. The in-memory store is API-equivalent for tests and the
`no-redis` profile and derives open listings by scanning sessions.

The location and per-user index sets are pruned lazily by `listOpenSessions`:
missing, expired or mismatched ids are removed while listing, so a lost delete
cannot leak entries forever. `listOpenSessions` is location-indexed and, when
`mineOnly=true`, user-indexed; it loads matching session values in one
`MGET` rather than one read per session, and the unsaved listing returns at
most 200 summaries.

Each session also carries a nullable `sessionRef` allocated from
`seq_purchase_activity_session_ref` and copied into its `purchase_activity` rows
in the location schema. Sessions stored before `sessionRef` existed allocate one
on their next mutation or logged failure; their `sessionRef` stays null until
then. The `purchase_activity` table is an append-only audit log (`purchase_id`,
`session_id`, `session_ref`, `action`, `outcome`, `failure_code`,
`failure_message`, `details`) mirrored from `sale_activity` by code only.

Header and line mutations save the session store, then record their success
activity before returning the updated response. `saveDraft` and `placeOrder`
commit the database work first and then update the store; if that store write
fails the request returns `STORE_NOT_UPDATED` and the committed draft is
recovered from the `purchase_activity` marker instead of creating a duplicate.
A failed order delete returns `STORE_NOT_UPDATED` with a message that the order
was placed and the Purchases list should be refreshed; a retry is refused by the
ordered-purchase recovery marker. A failed discard delete returns
`STORE_NOT_UPDATED` and leaves the session open. Unreadable request bodies
record a failed activity row through the endpoint advice.

Locking: every mutation holds `purchase-session:lock:{sessionId}` (30s expiry,
renewed every 10s while the request runs, 5s wait, 50ms poll) around the whole
handler. The handlers are deliberately not `@TransactionalOnLocationSchema`;
the services they call own their transactions. That makes the lock span the
database commit **and** the store write, which a transaction-scoped lock would
not. Both renewal and release use token-checked Lua scripts so one request can
never extend or release another request's lock.

`start` locks the purchase id while it checks for an existing session and
either returns it passively or creates the session. A mutation only ever locks
the session id, so the lock order cannot cycle.

`lastAccessedAt` / `lastAccessedById` are bumped by `acquireSession` and every
touched mutation; `lastUpdatedAt` is bumped by mutations and saves. `start`'s
existing-session short-circuit and `listOpenSessions` are passive. The response
uses these timestamps for `uiOptions.showActiveUserWarning` (`true` when the
last access was by another user and less than five minutes ago); the summaries
expose both users' display names.

---

## 5. Validation Split

| When               | Who                                                                                         | What                                                                                                                      |
| ------------------ | ------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------- |
| Every request      | `ModuleGateInterceptor`                                                                     | Location holds `INVENTORY_MANAGEMENT`                                                                                   |
| Barcode request    | `PurchaseSessionLineHandler`                                                                 | Location holds `BARCODE_SCANNING` before any barcode is resolved, including a replayed scan batch                     |
| Every load/mutation| `PurchaseSessionValidator.guardLocation`                                                    | The session belongs to the request's location                                                                           |
| Every mutation     | `PurchaseSessionValidator` in `PurchaseSessionUpdateFinalizer`                              | No duplicate product; every line total and the purchase total within `MAXIMUM_TRANSACTION_AMOUNT`; session stored only after validation |
| Line additions     | `PurchaseSessionLineChangeContextBuilder`                                                   | Products are active at this location; the chosen unit belongs to the product's unit group                               |
| Save draft         | `PurchaseSessionValidator.validatedForSave` then `PurchaseDraftDriftGuard`                  | Session is `DRAFT`; structural validation; every line product is active; linked draft unchanged outside the session     |
| Place order        | `PurchaseSessionValidator.validatedForSave`, line/cost guards, `PurchaseDraftDriftGuard`, then `PurchaseService` | Session is `DRAFT`; structural validation; all products active; at least one line; positive unit costs; linked draft unchanged; supplier active; purchase still `DRAFT` |

`PurchaseService` remains the final authority for supplier/product checks and
for the DRAFT-only transition. The session guards catch the same problems early
so the cashier gets a clear message before persistence.

A product can be inactive after a draft was saved. The session still loads it
(the snapshot has no active filter) so the user can remove or edit it; the
response marks that line `productActive = false`, adding the same product again
is refused by the active-product guard, and both `saveDraft` and `placeOrder`
are refused until the inactive line is removed. `PurchaseService` only checks
newly added lines on draft updates, so the session guard is what protects an
existing draft line that later went inactive.

---

## 6. Draft and Order Mapping

`PurchaseSessionPersister` is the only class that maps a session to the existing
purchase API.

- **No purchase yet** -> `PurchaseService.createDraft` / `createOrder` with
  `PurchaseCreateDto`. Every line is an addition; a saved line without a
  purchase is refused rather than silently dropped.
- **Existing DRAFT** -> `PurchaseService.updateDraft` / `convertDraftToOrder`
  with `PurchaseUpdateDto`:
  - `supplierId`, `notes`, `dateOrdered`, `orderedById` are always sent (as
    `Optional`), because the session is the source of truth. An explicit null
    clears the field; ordering falls back to now/current user when null.
  - session-only lines -> `linesToAdd`
  - saved lines -> `linesToUpdate` (all of them; idempotent)
  - `removedLineIds` -> `linesToRemove`

After persistence, `PurchaseSessionSaveResultApplier` rebuilds the session from
the `PurchaseResponseDto`: the purchase id and reference number, the persisted
status, the supplier header, and a persisted identity for every line. For a
`DRAFT` response it also records a fresh `PurchaseDraftSignature`; an `ORDERED`
response clears it. This is also how a draft save returns the newly minted
reference number to the client.

Before persisting a linked session, `PurchaseDraftDriftGuard` fetches the
current draft snapshot and compares its signature with the session's baseline.
If the draft changed outside the session (for example through the legacy
purchase endpoints), the save/order is refused with a message asking the user to
refresh and reopen the purchase. The signature normalises decimals (trailing
zeros dropped) and keeps the order date at whole-second precision so a Postgres
round trip does not look like a change. A session stored before signatures
existed (nullable `purchaseSignature`) skips the drift check until its next
save.

`PurchaseSessionCommitter` runs the persistence step (`PurchaseService`) and its
`purchase_activity` success row in one database transaction. On a first save it
also bulk-attaches earlier rows for the session to the new purchase id. This
means a draft or order that committed always has a matching activity marker even
if the Redis store then fails.

On `saveDraft`/`placeOrder`, `PurchaseSessionDraftRecovery` looks for that marker
when the session still has no `purchaseId`. If a previously committed draft is
found, the session is rebuilt from it (preserving `createdById`, `createdAt` and
`sessionRef`) and the retry updates that draft instead of creating a duplicate.
If an order was already committed from the session, a retry is refused with a
message to refresh the purchases grid.

`placeOrder` builds the response **before** deleting the Redis session, so the
client gets the final `ORDERED` card with its reference number even though the
session is gone. `saveDraft` keeps the session alive with persisted line ids, so
a second save is an update rather than a duplicate create.

Deliveries and supplier payments are **not** part of the purchase session.
They continue to use the existing purchase endpoints.

---

## 7. Barcode Scans

`barcodesToAddOrIncrement` is folded into the same line request by
`PurchaseSessionBarcodeLineFolder`. The rules mirror the sale session:

1. `BARCODE_SCANNING` is checked first; without it the request answers 403
   before any barcode is resolved.
2. Barcodes are trimmed; a barcode listed twice was scanned twice.
3. `LocationProductBarcodeScanner.findForPurchase` resolves the batch in one
   query per step and returns found products plus `RefusedBarcodeDto`s.
4. Each scan folds into the first of:
   - a pending update for the product's line (quantity + 1, keeping its unit and
     cost);
   - the product's line itself (quantity + 1, in the line's own unit and cost);
   - a pending addition of the product (quantity + 1);
   - otherwise, an addition of one in the base unit at the product's last
     purchase price (0.00 when it has never been purchased).
5. A line removed in the same request stays removed; its scan starts a fresh
   line.
6. A refused scan never blocks the good ones. Refusals come back in
   `refusedBarcodes`, in scan order, for this response only.

`scanBatchId` makes a retried batch idempotent: the session stores the last id it
processed, and a request repeating it returns the current session unchanged
without applying scans, additions, updates or removals again. The barcode module
gate still runs before the replay check, so a retried scan batch cannot bypass
the module grant.

A scanned product with no prior purchase price gets `0.00`, which a draft may
hold but an order may not (the order guard requires a positive unit cost). The
client must edit the cost before placing the order.

---

## 8. Differences from the Existing Purchase Endpoints

- The existing `PurchaseEndpoint` routes are untouched; this is a parallel,
  opt-in flow.
- The session holds the whole order in Redis, so header and line edits are
  cheap and do not touch Postgres until `draft` or `order`.
- The session loads a read-only snapshot of a draft, not a managed entity, so
  there is no JPA detached-entity/lazy-loading risk.
- There is no `@Version` on the purchase row, so the session's
  `PurchaseDraftSignature` detects out-of-band edits instead: a linked session
  refuses to save or order when the current draft differs from what it loaded
  or last saved. Concurrent sessions for the same draft are also prevented by
  the purchase-id lock in `start` and the by-purchase index. The signature check
  runs inside `PurchaseSessionCommitter`'s transaction after locking the
  purchase row, so a legacy edit racing with the save is observed by the check
  and the drift guard is serialized with the purchase update.

---

## 9. Pitfalls

- **The session is not the database.** A crash or a 2-hour expiry loses unsaved
  edits. Only `draft` and `order` write to Postgres.
- **A failed Redis write after a committed draft save leaves the session
  stale.** The error still asks the user to refresh and reopen the purchase from
  the grid. Retrying the same save is also safe: the atomic activity marker lets
  `PurchaseSessionDraftRecovery` rebuild the session from the draft the first
  save created instead of creating a second draft. If the order itself was
  already committed, the retry is refused rather than creating a second order.
- **An order deletes the session, never the purchase.** The purchase remains at
  `ORDERED` and is visible in the normal purchase search.
- **Every persisted line is sent as an update on save.** This is intentional:
  it makes the session authoritative and keeps the mapping simple. Unknown line
  ids are skipped by `PurchaseLinesResolver`, so a stale id cannot delete
  someone else's line.
- **`PurchaseSessionLineIdentity` must carry exactly one id.** A request with both or
  neither is rejected while the body is read.
- **Line order follows the session.** New lines are appended, and a save
  rebuilds the list from the `PurchaseResponseDto`, so the order matches the
  database after persistence.
- **Removed line ids are kept until a successful save.** They are not shown in
  the response; a line removed and then re-added becomes a remove + add pair on
  the next save.

---

## 10. Tests

Unit tests live under
`src/test/kotlin/app/myliberty/easy_records/locations/business/retail/purchase_session/`:

- `PurchaseSessionInMemoryStoreTest` - id/purchase/open lookups, replace, delete
- `PurchaseSessionValidatorTest` - duplicate products, update targets, order guards, total ceilings, active-product save guard
- `PurchaseSessionBarcodeLineFolderTest` - folds, duplicates, refusals
- `PurchaseSessionLineChangeContextBuilderTest` - active guard, missing-product and inactive-product refusal, unit conversion lookup
- `PurchaseSessionLineChangeApplierTest` - additions, updates, removals
- `PurchaseSessionPersisterTest` - create vs update mapping, order mapping
- `PurchaseSessionSaveResultApplierTest` - session rebuilt from a purchase response and signature recorded/cleared
- `PurchaseSessionSaveLifecycleTest` - draft stays open, order closes the session, inactive products and external draft edits are refused, failed order store delete is refused as store not updated
- `PurchaseSessionLoaderTest` - draft signature captured on load; non-draft refused
- `PurchaseDraftDriftGuardTest` - unchanged draft allowed, header/line/status drift refused, normalisation
- `PurchaseSessionUpdateFinalizerTest` - invalid mutations are not stored
- `PurchaseSessionHandlerTest` - idempotent abandon, abandon store failure, location guard, passive start, active-user warning, passive unsaved summaries, response shape
- `PurchaseSessionRequestDtosTest` - `userProvidedQuantityOrdered` wire field for add/update requests
- `PurchaseSessionUiOptionsBuilderTest` - capability flags and blockers
- `PurchaseSessionCopierTest` - copied session clears identities/header fields and keeps costs
- `PurchaseSessionDraftRecoveryTest` - rebuild from a committed draft, duplicate-order refusal
- `PurchaseSessionLineHandlerTest` - barcode module gate before the replay check, replayed batch returns the unchanged session
- `PurchaseSessionActivityReaderTest` - existing session, expired session and unknown session reads
- `PurchaseSessionFailureRecorderTest` - failure context, missing session-ref allocation, unreadable body codes

`PurchaseActivityRecorderTest` and `PurchaseActivityLogTest` live under
`purchase_activity/api/` and cover audit writes, recovery markers, ambiguous
recovery refusal and bounded reads. `LocationProductServiceGuardAllActiveTest`
lives under `location_product/api/` and covers missing and inactive product
refusals. The Cucumber feature
`purchase_session/purchase_session_order_building.feature` covers the session
endpoints, draft/order persistence, refusals, audit rows and activity reads
after a session is discarded or ordered against the real schema.

`ArchitectureTest` covers the package boundaries and the module-gate rules.
`TableRegistryCompletenessTest` covers the `purchase_activity` table registry entry.
