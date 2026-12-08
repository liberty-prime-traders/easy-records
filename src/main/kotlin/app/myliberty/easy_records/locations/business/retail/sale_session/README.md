# Sale Session Package — Rules & Expectations

This document is the canonical reference for **how a sale session behaves** in
Easy Records. A sale session is the **only** path to creating or confirming a sale.

If you are about to change behavior inside this package, scan this file first
and update it when the rule changes.

---

## 1. Scope & Public Surface

The package lives at:

```
locations/business/retail/sale_session/
locations/business/retail/sale_session/api/
```

Public surface (everything else in this package is internal). `api/` is grouped by role:

| Subpackage    | Holds                                                                          |
|---------------|--------------------------------------------------------------------------------|
| `api/model`   | The session and its parts: `SaleSession`, header, lines, adjustments, payments, totals, `SessionIdentity` |
| `api/dto`     | Request and response DTOs                                                       |
| `api/handler` | The handlers behind the endpoints                                               |
| `api/commit`  | The draft, confirm and void pipelines                                           |
| `api/rules`   | `SaleSessionAction`, `SaleSessionRules`, `SaleDiscardAction`                    |


| Class                          | Purpose                                                                      |
|--------------------------------|------------------------------------------------------------------------------|
| `SaleSessionHandler`           | Start, abandon, list, get a session                                          |
| `SaleSessionHeaderHandler`     | Patch contactId, soldById, dateSold, notes                                   |
| `SaleSessionLineHandler`       | Add, update, remove session lines                                            |
| `SaleSessionAdjustmentHandler` | Add, remove session adjustments                                              |
| `SaleSessionPaymentHandler`    | Add, remove session payments                                                 |
| `SaleSessionDraftSaver`        | `saveDraft`, `validateAndSave` — the draft save pipeline                      |
| `SaleSessionPaymentHandler`    | `add`, `remove` — thin entry; the work lives in the `payment/` package        |
| `SaleSessionConfirmer`         | `confirm` — the confirm pipeline                                             |
| `SaleSessionVoider`            | `voidSale` — the discard / void pipeline                                     |

Internal collaborators (do not call from outside `sale_session`):

- `SaleSessionStore` — storage interface; `SaleSessionRedisStore`
  (default, `!no-redis`) or `SaleSessionInMemoryStore` (`no-redis` profile)
- `SaleSessionBuilder` — stamps session id, location, user and timestamps from the request context; the loader
  composes the rest (sale link, header, lines, adjustments, payments, reservation state) onto it
- `SaleSessionLineChangeApplier` — builds added lines, applies line updates, reconciles the adjustments tied to them,
  and removes lines (releasing the stock hold of a saved one); `SaleSessionLineHandler` decides the order
- `SaleSessionLineActivityRecorder` — diffs the lines before and after a change and writes the line added, quantity
  changed, unit changed, removed and restored activity rows
- `SaleSessionLineHandler.applyLineChanges` is one route that can refuse for several reasons, so each step tags its
  `SaleFailure` with its own action (`LINE_ADDED` for an addition or the add-line guard, `LINE_QUANTITY_CHANGED` for updates,
  `LINE_REMOVED` for removals) through `withActionIfUnset`; the route's `@RecordsSaleActivity` action is only the fallback for
  a failure that names none
- A refusal a user can cause must be a `SaleFailure` with a code, or the activity log records it as `UNEXP`.
  `SaleFiscalPeriodGuard` (`sale_activity/api`) turns a date with no open fiscal period into
  `SaleFailureCode.Sale.NO_OPEN_FISCAL_PERIOD`; `FiscalPeriodService.requireOpenForDate` is core and throws a plain exception
- `SaleSessionLoader` — `loadFromSale` rehydrates an existing `SaleEntity` into
  the session shape via `DomainToSessionMapper`; `newSession` mints a fresh
  empty session
- `SaleSessionCopier` — `copyFromSale` mints a new unsaved session from one source sale;
  `copyFromSalesWithSourceReferences` copies the lines and adjustments of 2 to 20 distinct sales of one contact
  (`guardConsolidationSelectionSize`, `guardSingleContactAcrossSales`) under fresh identities, each adjustment pointed at
  the copy of its own sale's line, with `<reference> - <notes>` lines for sources that have notes. The copy keeps every
  line as it was, so a product can appear on several lines; `consolidation/line_merge` (see `consolidation/README.md`) is what folds them together
- `SaleSessionAssembler` — orchestrates response/summary DTO assembly;
  delegates per-bean translation to `SessionToResponseMapper` (MapStruct)
- `SaleSessionValidator` — runs structural validation on every mutation
- `SaleSessionTotalsCalculator` — recomputes totals after every mutation
- `SaleSessionUpdateFinalizer` — touch → recompute → validate → save → buildResponse
  pipeline invoked by every mutation handler

Architectural boundary:

```
sale_session/ → may call sale/api/, sale_adjustment/api/, sale_payment/api/, stock/api/
sale/         → knows nothing about sale_session (convention)
```

`sale_session → stock/api/` is used by `SaleSessionStockOverlay` to populate the
three per-line storage quantities (`storageQuantityOnHand`, `storageQuantityReserved`,
`storageQuantityAvailable`), held exact and unrounded; the response derives its `quantityOnHand` / `quantityReserved` /
`quantityAvailable` (product base unit) from them. It calls `StockAvailabilityFetcher.fetch` (shared with
`LocationProductWithAvailabilityAssembler` and `stock_transfer`'s
`ReconciledTransferLineFetcher.draftLines`) for the sale-agnostic baseline —
on-hand balance netted against the **total** of live reservations, no
exclusion — then separately calls `StockReserver.loadReservationBreakdown`
itself to read this session's own reservation via
`ProductReservations.forSale(session.saleId)` and adds it back onto
`quantityReserved`/`quantityAvailable`, so editing a line in a DRAFT session
does not count its own prior reservation against itself. This is a second,
accepted duplicate `loadReservationBreakdown` call (one inside the shared
fetcher, one local to the overlay) — the same tradeoff `stock_transfer`'s
README documents for `guardSufficientStock`/`consumeStockForDispatch`. The
overlay is advisory only — it never throws. Session mutations and loads run
it so the UI can warn the cashier when a requested quantity exceeds
availability; the hard reject happens at `saveDraft` / `confirm` via
`SaleValidator.guardSufficientStockForSale`.

A removal sent to `SaleSessionLineHandler.applyLineChanges` (`removals`, applied after the
request's additions and updates so edits to the other lines are kept) is a partial exception
to the buffered model: when a removed line is persisted (`identity.id != null`),
`SaleSessionLineChangeApplier.removeLines` eagerly calls `StockReserver.clearBySaleLineIds(...)` so the stock hold is
released immediately rather than waiting for `saveDraft`. This prevents
phantom reservations from blocking other customers while the cashier hasn't
yet committed the edit. The `SaleLineEntity` itself stays buffered — it
gets dropped at `saveDraft` via `SaleLineSync`. Consequence: abandoning a
session after a removal leaves the line in DB but with no reservation;
re-opening the sale will show the line again and `saveDraft` will re-reserve
fresh (or fail with insufficient stock if another sale claimed it in the
interim).

`ArchitectureTest` enforces the `.api` boundary symmetrically — every domain's
non-`api` classes are package-private to that domain. The "sale never imports
sale_session" direction is a convention upheld by review, not by the test.

---

## 2. Lifecycle

```
[New Sale btn] ──► SaleSessionHandler.start({contactId})
[Edit Sale btn] ──► SaleSessionHandler.start({contactId, saleId})
[Copy Sale btn] ──► SaleSessionHandler.start({copyFromSaleId})
                          │
                          ▼
        ┌────────── session in Redis (TTL 2h) ──────────┐
        │  Mutations stay in Redis. Each mutation:       │
        │   1. load session                              │
        │   2. apply edit                                │
        │   3. recompute totals                          │
        │   4. validate structurally                     │
        │   5. save session                              │
        └─────────────────────┬──────────────────────────┘
                              │
      ┌────────────────────┬────────────────────┬────────────────────┐
      │                    │                    │                    │
      ▼                    ▼                    ▼                    ▼
POST {id}/draft     POST {id}/confirm    POST {id}/payments     POST {id}/void     DELETE {id}
DraftSalePersister  ConfirmedSalePersister (CONFIRMED branch:    SaleUpdater.       (abandon)
(persists at        (persists at          SalePaymentService    voidSale           drops session,
 DRAFT status;       CONFIRMED status;    .recordPayment        (DRAFT→DISCARDED  no DB writes
 session lives on)   then deletes         per add call)         or CONFIRMED→
                     session)                                   VOIDED; then
                                                                deletes session)
```

`saveDraft` flushes pending state to the DB and keeps the session alive for
further edits; only `confirm` and `abandon` actually terminate the session.

`SaleSessionHandler.start` short-circuits when an active session already exists
for the supplied `saleId` — returns the existing one (one-session-per-sale
guarantee).

`start({copyFromSaleId})` mints a new unsaved DRAFT session from a DRAFT, VOIDED or DISCARDED sale
(`SaleSessionCopier.copyFromSale`); a CONFIRMED source is rejected by `guardSourceSaleCopyable`, because copying
a sale that really happened makes an accidental duplicate easy. It never short-circuits, and may be called
repeatedly for the same source. It reads the persisted sale, so unsaved edits in the source's open session are not copied. The copy
has `saleId = null`, fresh transient identities on every line and adjustment (adjustments re-keyed to the new
line identities), no payments, `contactId` and `notes` carried, and `referenceNumber`, `soldById` and
`dateSold` blank. Lines keep the stored `defaultSalePrice`, `lineTotal` and
`storageUnitsPerUserProvidedUnit`; adjustment amounts are recomputed by the normal totals pass. `productsVersion`
starts at 1 so the unreserved-changes warning shows. No void info carries over. The response's `id` is the session
id; `saleId` is the persisted sale's id (null until the first save) and is what the UI sends as `copyFromSaleId`.

Loading is **status-agnostic** — sales in any state (DRAFT, CONFIRMED, VOIDED,
DISCARDED) can be loaded into a session for display. The session records the
sale's status at load time as `originalStatus`, which gates what mutations the
handlers allow:

| `originalStatus` | Lines / adjustments / header | Add payment                      | Remove payment                                                              | Save path              |
|------------------|------------------------------|----------------------------------|-----------------------------------------------------------------------------|------------------------|
| `DRAFT`          | ✅ allowed                    | ✅ allowed (buffered)             | ✅ transient: dropped; persisted: voided (row stays, marked)                 | `saveDraft`, `confirm` |
| `CONFIRMED`      | ❌ rejected                   | ✅ allowed (recorded immediately) | ✅ persisted only: voided (row stays, marked)                                | none (no commit step)  |
| `VOIDED`         | ❌ rejected                   | ❌ rejected                       | transient: n/a (unreachable); persisted: rejected (`guardSaleNotVoided`)    | none (view-only)       |
| `DISCARDED`      | ❌ rejected                   | ❌ rejected                       | transient: n/a (unreachable); persisted: ⚠️ leaks through (see prose below) | none (view-only)       |

`SaleSessionValidator.guardAllowed` (the kind table, then the DRAFT-only status rule) enforces the
line/adjustment/header rules and `SaleSessionValidator.canAddPayments` gates add-payment. The commit
handler calls `guardAllowed` before either commit path. There is no status
guard on the transient-discard branch: transient payments only exist on
DRAFT sessions by construction (CONFIRMED-session adds short-circuit to
`persisted` identities, and VOIDED/DISCARDED sessions reject `add` outright),
so the transient drop branch is only reachable on DRAFT.

The single `DELETE /payments` endpoint handles both removal cases: when the
payment's `SessionIdentity` is `transient` the handler drops it from the
session in-place; when it's `persisted` the handler forwards to
`SalePaymentService.voidPayments` (a `voidReason` is required in that case),
which in turn calls `SalePaymentValidator.guardSaleNotVoided`. That keeps the
frontend wire-protocol uniform — server decides which side to take based on
the payment's identity. Note `guardSaleNotVoided` only checks the VOIDED
status; DISCARDED is not blocked there, so removing a persisted payment from
a DISCARDED-loaded session is not currently rejected on the service side.

For new sales (no `saleId`), `originalStatus` is seeded to `DRAFT`.

CONFIRMED-session payments **short-circuit**: `SaleSessionPaymentHandler.add`
calls `SalePaymentService.recordPayment` immediately, then folds the persisted
payment back into the session so the cashier's view stays in sync. There is no
separate commit step — every CONFIRMED-session payment exists in the DB the
moment the handler returns. DRAFT sessions buffer payments in the session and post them at `saveDraft` /
`confirm`. Every buffered payment has a `PENDING` row in `sale_payment_intent` (see that package's README), written
as soon as it is added. `StagedPaymentPoster.postStagedPayments` is the one place that decides when staged payments
post: a named customer's post at once, by saving the draft (the first payment on a session with no saved sale saves
it first, and a customer chosen after walk-in payments were taken posts them the same way). A walk-in draft save never
posts payments: walk-in payments post only at `confirm`. Reopening a DRAFT sale restores its `PENDING`
rows as buffered payments. Removing a persisted
payment from a CONFIRMED session routes through `SalePaymentService.voidPayments`
with a `voidReason`.

---

## 3. SessionIdentity

Every row in a session (line, adjustment, payment) carries a
`SessionIdentity` exposed on the row as `identity` (not `id` — the field is
deliberately named after its type so callers don't confuse it with a plain
UUID). Adjustments also carry a `saleSessionLineIdentity: SessionIdentity?`
pointing at the sale session line they're attached to (null = order-level).

```
SessionIdentity
  ├── id: UUID?          — set when the row exists in DB
  └── transientId: UUID? — set when the row only exists in Redis
```

- Exactly one is non-null — enforced by the constructor.
- Frontend echoes it back as-is when targeting a row.
- On commit:
  - `id != null`:
    - **lines** are updated in place — `SaleLineSync` writes the
      current session values for `locationProductId`, `userProvidedQuantity`, `unitId`,
      `lineTotal`, `storageUnitsPerUserProvidedUnit` onto the existing entity.
      `locationProductId` never changes (no session handler mutates it);
      `lineTotal` is recalculated by `SaleSessionLineHandler.applyLineChanges`
      whenever an add or update entry touches the line, and only then (see Pitfalls §8).
    - **adjustments** and **payments** are kept untouched — there are no
      "update" handlers for these in-session, so existing rows can only be
      retained or removed/voided, never mutated
  - `transientId != null` → insert a new row, flip `transientId` to `id` after.
    For adjustments, `applySaleSaveResult` also flips `relatedSaleLineIdentity`
    from transient to persisted when the referenced line was newly inserted in
    the same commit, keeping adjustment→line references consistent after save.
  - Adjustments missing from the input are deleted by `SaleAdjustmentSyncer`.
    Payments work differently: `SalePaymentAppender.appendNew` only ever
    inserts new (`existingId == null`) payments; persisted payments are
    neither updated nor deleted at commit. The supported way to reverse a
    posted payment is `DELETE /payments` with a `voidReason`, which goes
    through `SalePaymentService.voidPayments` and marks the row voided
    in-place — the session keeps the payment with `voidedReason` set rather
    than removing it from its list.

`SessionIdentity.key()` returns whichever UUID is set; use it as a lookup key
inside the session.

---

## 4. Storage

`sessionId` is a `UUID` end-to-end — generated by `SaleSessionHandler.start`,
echoed by every endpoint, and stored on `SaleSession.sessionId`. The Redis
keys below string-encode the UUID at the boundary (`.toString()`) and decode
on read (`UUID.fromString`).

Up to two Redis keys per session plus a global index:

```
sale-session:{sessionId}      → JSON-serialized SaleSession (TTL 7200s, hard-coded)
sale-session:by-sale:{saleId} → sessionId text (set only when session.saleId != null)
sale-session:open             → SET of sessionId text driving `listOpenSessions()`
```

`SaleSessionRedisStore` keeps all three in lockstep on every save / delete.
`SaleSessionInMemoryStore` is API-equivalent for tests / local dev.

Redis is written after the database commit: `SaleSessionRedisStore` registers its `save` / `delete` as an
`afterCommit` callback when a transaction is active, so a rolled-back request never reaches the store. A Redis
failure after the commit surfaces to the caller with the database changes already committed, and the session in
Redis is then behind the database. The handler's response is built from the in-memory object, not read back.

A session that never learned its first draft exists (the store write failed after the commit) would save a second
draft on retry. `SaleSessionDraftRecovery` prevents that: for a SALE session with no `saleId`, it looks up a
successful `DRAFT_SAVED` activity row for the session id and, if one exists, rebuilds the session from that sale
(keeping the session's own `sessionRef`, creator and creation time). It runs at the start of add-payment and
save-draft.

Requests on one session are serialised by `SaleSessionLock` (`SaleSessionRedisLock`, key
`sale-session:lock:{sessionId}`, 30s expiry, 5s wait then `SES10`). `SaleSessionActivityAspect` takes it around
each `@RecordsSaleActivity` endpoint, outside the handler's transaction, and releases it after the commit and the
Redis write. A transaction-scoped database lock would release at commit, before the Redis write.

`lastAccessedById` + `lastAccessedAt` update on every mutation
(`SaleSessionUpdateFinalizer.finalize` → `markTouched`), on
`SaleSessionHandler.acquireSession` (→ `markVisited`), and on successful
`saveDraft` (the persister bumps both inside `applySaleSaveResult` before saving).
`start` short-circuits and `listOpenSessions` are passive — they don't bump
the timestamp. This is what drives `SaleSessionSummaryDto.activeUser`.

`uiOptions.showActiveUserWarning` is true only when the response is built from a session the caller has not touched:
every other path stamps the caller before the response is built, so the caller is always the last accessor there.
That leaves `start` on a sale that already has an open session (the passive short-circuit) as the one path that
warns, and only while the last access by someone else is under five minutes old.

---

## 5. Validation Split

| When           | Who                      | What                                                                                                                                                                                                                                                                                                                |
|----------------|--------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Every request  | `ModuleGateInterceptor` | The location holds the `SALES` module. `SaleSessionEndpoint` carries `@RequiresModule(Module.SALES)`, so a `STORE` location cannot start, edit, consolidate or void a session. |
| Line addition  | `SaleSessionLineChangeApplier` | The product is active and has a default sale price (`SaleFailureCode.Line.NO_DEFAULT_PRICE`). `search-for-sale` hides unpriced products, but a client can send any location product id, so the line itself is checked. |
| Every mutation | `SaleSessionValidator`   | Positive quantities, no duplicate products, valid adjustment line refs, adjustment reason + direction valid, positive payments, every line total, adjustment amount, the subtotal and the sale total within `Decimals.MAXIMUM_TRANSACTION_AMOUNT`, line + order discount ceilings                                                                                                                                                      |
| Save Draft     | `DraftSalePersister`     | If any payments in the input, future-date guard + fiscal period open; stock availability for requested quantities (`SaleValidator.guardSufficientStockForSale`); optimistic `@Version` check on `SaleEntity` (existing sales only). Note: drafts do NOT enforce a payments-within-payable-total ceiling.              |
| Confirm        | `ConfirmedSalePersister` | At least one line (enforced upstream by `SaleSessionValidator.guardNonEmptyLines`); future-date guard; fiscal period open; walk-in full coverage (enforced upstream); payments within payable total (enforced upstream); stock availability for requested quantities (`SaleValidator.guardSufficientStockForSale`); FIFO stock consumption; optimistic `@Version` check on `SaleEntity` (existing sales only). |

Structural validation runs on **every** mutation; commit-time guards run only
when the session is committed. The commit-time guards exist because the world
can change while the session sits in Redis (stock moves, fiscal period closes,
product gets deactivated).

---

## 6. Save Flow

### Save Draft (`POST /secured/sale-sessions/{sessionId}/draft`)
```
1. SaleSessionDraftSaver.saveDraft
2. `guardAllowed` (`SAVE_DRAFT` / `CONFIRM`), recompute totals, run full structural `validate`
   (`loadAndValidate`, which also runs `guardNoInactiveProducts`)
3. transform SaleSession → SaleSaveRequest (`SessionToSaveRequestMapper`)
4. DraftSalePersister.saveDraft:
     - if payments present: guard date-not-future + fiscal period open
       (`guardFiscalIfPayments`)
     - load-or-create SaleEntity at DRAFT (`loadDraftAtVersion` for existing —
       rejects non-DRAFT or version mismatch; new sales skip the version
       check and start at DRAFT)
     - sync lines (`SaleLineSync.sync` — insert new, update existing,
       delete missing)
     - clear reservations for this sale; if any persisted lines remain,
       guard stock availability (`guardSufficientStockForSale`), then re-reserve
     - SaleSaveFinalizer.finalize:
         - sync adjustments (`SaleAdjustmentSyncer.sync` — delete missing,
           update kept, insert new)
         - apply line + adjustment totals onto the sale (`SaleTotalsApplier`)
         - append new payments only (`SalePaymentAppender.appendNew`)
         - set `paymentStatus`, save sale
5. apply outcome to session (`SaleSaveResultApplier.apply`):
   saleId, version, sync header (`referenceNumber`, `dateSold`, `soldById`
   from the persisted entity), flip transient→id where applicable, copy the
   resolved `paymentDate` onto each new session payment, bump
   `lastUpdatedAt` / `lastAccessedAt` / `lastAccessedById`
6. recompute totals, save session back
```

### Confirm (`POST /secured/sale-sessions/{sessionId}/confirm`)
```
1. SaleSessionConfirmer.confirm
2. `guardAllowed` (`SAVE_DRAFT` / `CONFIRM`), recompute totals, run full structural `validate`
   (`loadAndValidate`, which also runs `guardNoInactiveProducts`)
3. `guardNonEmptyLines`, `guardWalkInFullyCovered`, `guardPaymentsWithinTotal`
4. transform SaleSession → SaleSaveRequest (`SessionToSaveRequestMapper`)
5. ConfirmedSalePersister.confirm:
     - guard date-not-future + fiscal period open (always, not gated on
       payments-present like the draft path)
     - load-or-create SaleEntity (`loadDraftAtVersion` for existing —
       rejects non-DRAFT or version mismatch; new sales start at CONFIRMED)
     - assign header, save sale
     - clear reservations for this sale (`clearBySales`) — before sync, same
       FK-ordering reason as the draft path
     - sync lines (`SaleLineSync.sync`)
     - guard stock availability (`SaleValidator.guardSufficientStockForSale`
       — this sale's own reservations are already cleared, so it checks
       against every other sale's live reservations)
     - flip status to CONFIRMED
     - SaleSaveFinalizer.finalize:
         - sync adjustments (`SaleAdjustmentSyncer.sync`)
         - apply totals (`SaleTotalsApplier`)
         - append new payments (`SalePaymentAppender.appendNew`)
         - set `paymentStatus`, save sale
     - run FIFO consumption via `SaleStockUpdater.consumeStock` (acquires the
       PRODUCT advisory lock again immediately before consuming, as a
       physical-stock backstop)
     - publish `SaleConfirmedEvent` via `SaleConfirmedHandlerForKafka`
6. apply outcome to session (`applySaleSaveResult` — new ids, header
   sync from persisted entity (`referenceNumber`, `dateSold`, `soldById`),
   `paymentDate` copied onto each new session payment, `lastUpdated*` /
   `lastAccessed*` bumped), build response, delete the session
```

### Void (`POST /secured/sale-sessions/{sessionId}/void`)
```
1. SaleSessionVoider.voidSale(sessionId, SaleSessionVoidDto(reason))
2. load session; reject if session has no persisted saleId
3. delegate to SaleUpdater.voidSale(SaleVoidCreateDto(saleId, reason)):
     - DRAFT  → DISCARDED (clears reservations)
     - CONFIRMED → VOIDED (restores stock, writes SaleVoidEntity,
       publishes SaleVoidedEvent; requires today's fiscal period open)
4. reflect resulting status on the session, build response, delete session
```

Any response built for a `VOIDED` session — whether right after this flow or
on a later view of a persisted session — carries `saleVoidInfo` (voided-by,
voided-on, voided-reason), sourced from the sale's `SaleVoidEntity` via
`SaleDataFetcher.getSaleVoidInfo`. A `VOIDED` sale is expected to always have
exactly one `SaleVoidEntity`, written in the same flow that flips its status;
`SaleSessionAssembler` treats a missing one as a data-integrity violation and
throws rather than silently omitting the field.

### CONFIRMED-session payments (no commit step)
When `originalStatus == CONFIRMED`, `POST /secured/sale-sessions/{sessionId}/payments`
forwards the payment to `SalePaymentService.recordPayment` synchronously and
folds the persisted id back into the session. There is no batched commit
endpoint — each add is durable when the handler returns.

The persisters live in `sale/api/` but operate on a `SaleSaveRequest` DTO —
they do not know about `SaleSession`. The translation `SaleSession →
SaleSaveRequest` happens through `SessionToSaveRequestMapper`, called from
the session classes (`SaleSessionDraftSaver`, `SaleSessionConfirmer`, `SaleSessionVoider`). This keeps the package boundary intact.

---

## 7. Optimistic locking

`SaleEntity.version` is a `@Version`-managed `Long`. When a session was loaded
from an existing draft, the session captures the version at load time
(`SaleSession.saleVersion`). On commit, `SaleLocker.loadDraftAtVersion`
reloads the entity, asserts status is still DRAFT, and throws
`ObjectOptimisticLockingFailureException` upfront when the captured version
doesn't match — fail-fast at load time, rather than waiting for Hibernate's
flush-time conflict.

Mid-session operations that hit the sale row out-of-band must refresh
`SaleSession.saleVersion` so the next commit doesn't trip the check. Today
that means `SaleSessionPaymentHandler.add` (when `originalStatus == CONFIRMED`
and `SalePaymentService.recordPayment` runs) and `SaleSessionPaymentHandler.remove`
(when the payment was already persisted and routes through
`SalePaymentService.voidPayments`). Both bump `SaleEntity.version` via
`SaleUpdater.updatePaymentStatus`; the new version rides back on
`SalePaymentResponseDto.updatedSaleVersion` and the handlers copy it onto the
session before finalize.

---

## 8. Pitfalls

- **Persisted payments are not mutated at commit time.**
  `SalePaymentAppender.appendNew` only inserts payments with `existingId == null`;
  it does not update, delete, or validate the persisted payments already on
  the sale. The supported way to reverse a posted payment is `DELETE /payments`
  with a `voidReason`, which routes through `SaleSessionPaymentHandler.remove`
  → `SalePaymentService.voidPayments` and marks the payment row voided in
  place. The session keeps the payment with `voidedReason` set, so it stays
  visible to the cashier rather than disappearing from the list.
- **One session per sale.** `SaleSessionHandler.start({saleId})` returns the
  existing session instead of minting a new one; the `by-sale` Redis key is the
  source of truth.
- **Inactive products block commit, not editing.** `SaleSessionValidator.guardNoInactiveProducts` runs in
  `SaleSessionValidator.validatedForSave` (`saveDraft` and `confirm`), never in `validate()`: a copied or reloaded
  session may legitimately hold inactive lines and must stay loadable so the cashier can remove them. Each line
  response carries `productActive` for the UI. The same guard blocks an existing draft whose product was
  deactivated after it was saved.
- **Walk-in coverage is only enforced at confirm.** The mutation-time validator
  allows under-coverage so the cashier can build up payments incrementally.
- **Discount ceilings ARE enforced on every mutation.** Drafts can no longer
  go upside-down on discounts — this is a behavior change from the pre-session
  model.
- **`SaleSessionRedisStore` is the only class that touches Redis.** Nothing
  else in the app imports `RedisTemplate` / `StringRedisTemplate` — Redis
  access is fully encapsulated behind the `SaleSessionStore` interface.
- **A session line holds its gross `lineTotal`.** `SaleSessionLine` stores `defaultSalePrice` (per product base unit,
  captured on addition from `location_product.default_sale_price`), `baseUnitId` (snapshotted from
  `location_product.base_unit_id`), `storageUnitsPerUserProvidedUnit` (the line unit's size in the storage unit, captured when the
  line is added or its unit changes) and `lineTotal`, loaded from the persisted line and **never recomputed on load**.
  `SaleSessionLineHandler.applyLineChanges` recomputes it with `SaleSessionLine.lineTotal` from the current base unit size
  only when an add or update entry touches the line; confirm trusts the loaded total and the captured ratio and
  reprices nothing. `unitPrice` is derived (`lineTotal ÷ userProvidedQuantity`, half-up, scale 4) and never stored.
  Addition entries do not accept a `unitId`: new lines start at the product's base unit
  (`storageUnitsPerUserProvidedUnit` = the base unit's size). Switching to another unit of the product's group is an update entry;
  a unit outside the group is rejected by `LocationProductDataFetcher.getStorageUnitsPerUserProvidedUnit`. Update entries do **not**
  re-fetch `defaultSalePrice`. `DomainToSessionMapper` copies the persisted `default_sale_price`, `line_total` and
  `storage_units_per_user_provided_unit` straight back onto the line.
  The outbound `SaleSessionLineResponse` keeps its wire fields: `conversionFactor` and `baseQuantity` are display-only
  (`BaseUnitDisplay`: one division from the exact storage figures, `conversionFactor` half-up at 10 decimals, like the unit
  graph's factor, and `baseQuantity` rounded down at 4 decimals, computed with the base unit's current size, so a base-unit line is exactly 1). `lineTotal` is
  the **net** line total (stored gross total plus its adjustments, via `LineMappingContext`), never
  `quantity × netUnitPrice`. The stored gross total is not on the wire under that name. New additive fields:
  `storageQuantityOnHand`, `storageQuantityReserved`, `storageQuantityAvailable` and the breakdown texts.
---

## 9. Price Override

A cashier sets a custom price on a line by supplying `unitPriceOverride` in a
`SaleSessionLineUpdateDto`. The request field is a nullable `Money`: null means "price unchanged", and the client sends it
only when the cashier typed a price. The response always carries `unitPriceOverride`: the typed price when the line has an override, otherwise the
derived list `unitPrice` (for example 55.5556 per Piece, 4 decimals), which is display-only and never sent back. The server owns the adjustment
model — the client never knows about `PRICE_OVERRIDE` adjustments. The quantity is a `PositiveUserProvidedQuantity`, so it is positive with at most 2
decimals (`QuantityLimits`), and a typed price is rejected beyond the money scale when the request is read.

- `PriceOverrideReconciler` (called by `SaleSessionLineHandler.applyLineChanges`)
  stores the typed unit price. The `PRICE_OVERRIDE` adjustment has method `UNIT_PRICE_OVERRIDE` and `value` equal to the
  typed price. Its amount is `|computed line total − override total|`, where the override total is
  `unitPriceOverride × userProvidedQuantity` (`LinePricing.overrideTotal`, rounded once to cents). The signed difference comes
  from `LinePricing.overrideDifference`, shared by the reconciler (direction) and `AdjustmentAmountCalculator` (amount). The amount is recomputed on every
  save, so a quantity edit never touches the stored price. The direction is `DISCOUNT` when the override total is lower and
  `SURCHARGE` when higher; equal totals mean no adjustment. `value` and `direction` are immutable once the adjustment is
  saved, so a new typed price, or a flipped direction, replaces the adjustment under a fresh identity.
  **Unit change clears the override unless a new price is supplied:** when a line's unit changes and the client sends no
  price (or one equal to the existing effective price), the reconciler drops the `PRICE_OVERRIDE`; when the client supplies a different
  `unitPriceOverride`, it is a new explicit override against the updated line. Non-price-override line adjustments are
  always cleared on a unit change: `SaleSessionLineAdjustmentReconciler` drops any remaining line-level adjustment
  whose `relatedSaleLineIdentity` targets a unit-changed line. **No typed price:** a null `unitPriceOverride` keeps the
  existing override. A typed price that equals the current effective price at scale 4 (the override's `value`, otherwise
  the derived list `unitPrice`) is also unchanged. **Typing the list price resets the override:** a typed price is limited to
  the money scale, so a fractional list price (55.5556 per Piece) can only be re-entered rounded (55.56). A typed price that
  equals the updated line's list `unitPrice` at the money scale removes the existing override, or leaves the line without
  one, instead of recording the rounding difference as a surcharge or discount. A deliberate price that differs from the
  rounded list price by a cent or more is still an override.
- A typed `unitPriceOverride == 0` is allowed (cashier giveaway). Negative is
  rejected when the request is deserialized (`Money` is never negative).
- The `PRICE_OVERRIDE` adjustment is stored in Redis just like any other
  adjustment and persisted to the DB at `saveDraft` / `confirm` via
  `SaleAdjustmentSyncer`.
- `unitPriceOverride` on `SaleSessionLineResponse` is always populated:
  `SaleSessionAssembler.buildLineMappingContext` derives it as `(gross ∓ value) ÷ quantity` when an override exists, and
  falls back to the derived `unitPrice` otherwise — never stored in Redis or the DB directly.
- Mutual exclusivity (a line cannot carry both a `PRICE_OVERRIDE` and any
  other adjustment) is enforced structurally inside `validate()` via
  `guardLineOverrideExclusivity`, so it holds regardless of which entry
  point produced the state (line update, adjustment add, load-from-DB). It also keeps a percentage adjustment, whose
  base is the gross total, from stacking on an override.

## 10. Barcode Scans

A line request may carry `barcodesToAddOrIncrement`, a list of scans, beside its additions, updates and removals.
`SaleSessionBarcodeLineFolder` turns each scan into one more unit of the scanned product before the request applies, so the
scans and the pending edits go through `applyLineChanges` as one change. A client sends scans it held while a request was in
flight together; a barcode listed twice was scanned twice. A request carrying scans answers 403 `MODULE_NOT_GRANTED` while
`BARCODE_SCANNING` is not granted, before any barcode is resolved; requests without scans are unaffected. Each barcode is trimmed and resolved by
`ScannedBarcodeResolver` (`location_product/api`), through `ProductBarcodeDataFetcher` (organization `product_barcode/api`),
which knows only active barcodes, then to this location's product; the batch resolves in one query per step, and a barcode
repeated in the list resolves once. At most `MAX_BARCODES_PER_RESOLUTION` distinct barcodes go in one request. Purchases
resolve scans through the same resolver. Scans fold in list order, and each extra one lands on the first of:

- the update already pending for the product's line: its quantity goes up by one, keeping the unit and price it carries;
- the product's line itself: an update of its quantity plus one, in the line's own unit, with no `unitPriceOverride`, so
  the price is unchanged;
- an addition of the product in the same request: its quantity goes up by one;
- otherwise, a new addition of one.

So a repeated barcode finds the update or addition its earlier scan made and adds one more to it.

A line removed in the same request stays removed, and the scan starts a fresh line of one.

A refused scan never blocks the rest of the request: the good scans fold and every other change applies. The response
carries `refusedBarcodes` beside the session: in scan order, each refused barcode once, with its `refusalMessage` and
`canRegisterBarcode`, the same `RefusedBarcodeDto` a purchase scan returns. The list answers only the request that carried
the scans; the session keeps no refusals. Each refusal is logged as a failed `LINE_ADDED` with its own code and message:
`LIN10` (`BARCODE_INVALID`) for a format problem, `LIN11` (`BARCODE_NOT_REGISTERED`) for an unknown or expired barcode,
`LIN12` (`BARCODE_PRODUCT_NOT_AT_LOCATION`) for a product with no location product here or an inactive one. A request
whose scans are all refused and that carries no other line change leaves the session's lines and `productsVersion`
alone. `canRegisterBarcode` is true only for an unregistered barcode the caller may register (`REGISTER_NEW_BARCODE`);
it is the client's cue to offer registering it to a product, and the client never works the permission out itself.
Registering is a separate barcode attach call, which enforces the same permission; the client then sends its lines with
the product added the normal way.

A scan request carries a client-minted `scanBatchId`, and the session keeps the last one it saved as
`lastProcessedScanBatchId`, refusals or not. A request whose answer was lost may have saved, so the client resends the
batch under the same id. A request repeating the processed id skips its scans and applies the rest as sent; the client's
line updates carry absolute quantities, so they are safe to repeat. Its response still carries the batch's refusals,
since the client never saw the first answer, but they are not logged a second time. Refusals are logged only after the
session saves, so a request that fails logs none and its retry logs them once. The refusals are resolved again rather
than stored, so a barcode registered between the two requests is skipped with the batch and reported as nothing; storing
the first answer's refusals on the session would close that, should it ever matter. A request without a `scanBatchId`
folds its scans every time. The session keeps one id, so the guard holds while one client writes to the session at a
time. A second client on the same session (allowed, behind the active-user warning) can overwrite that id, just as its
save overwrites any other edit made in between.

## 11. Where Things Live

| Topic                           | Class(es)                                                                                                                                                                                                                          |
|---------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Session model                   | `SaleSession`, `SaleSessionHeader`, `SaleSessionLine`, `SaleSessionAdjustment`, `SaleSessionPayment`, `SaleSessionTotals`                                                                                                          |
| Identity                        | `SessionIdentity`                                                                                                                                                                                                                  |
| Storage                         | `SaleSessionStore`, `SaleSessionRedisStore`, `SaleSessionInMemoryStore`                                                                                                                                                            |
| Validation                      | `SaleSessionValidator`                                                                                                                                                                                                             |
| Price override reconciliation   | `PriceOverrideReconciler`                                                                                                                                                                                                          |
| Barcode scans                   | `SaleSessionBarcodeLineFolder`, `FoldedScans` and `RefusedScan`; `ScannedBarcodeResolver`, `ScannedBarcodeResolution` and `RefusedBarcodeDto` (`location_product/api`)                                                                                                                       |
| Totals                          | `SaleSessionTotalsCalculator`                                                                                                                                                                                                      |
| Load / mint / copy              | `SaleSessionLoader`, `SaleSessionCopier`, `DomainToSessionMapper`                                                                                                                                                                                       |
| Line merge (consolidation)      | `consolidation/`: `SaleLineMerger`, `PerProductLinesMerger`, `MergedQuantityCalculator`, `MergedAdjustmentsBuilder`, `MergedPriceOverrideBuilder`, `EffectiveLineTotal` (package `line_merge`)                                                          |
| Build response/summary          | `SaleSessionAssembler`, `SessionToResponseMapper`                                                                                                                                                                                  |
| Post-mutation pipeline          | `SaleSessionUpdateFinalizer`                                                                                                                                                                                                       |
| Session orchestration           | `SaleSessionHandler`, `SaleSession{Header,Line,Adjustment,Payment}Handler`, `SaleSessionDraftSaver`, `SaleSessionConfirmer`, `SaleSessionVoider`                                                                                                                                 |
| Save primitives (in sale/api)   | `SaleSaveRequest`, `SaleSaveResult`, `DraftSalePersister`, `ConfirmedSalePersister`                                                                                                                                                |
| Save sub-pieces                 | `SaleLineSync` (sale internal), `SaleSaveFinalizer` (sale internal), `SaleAdjustmentSyncer` (sale_adjustment/api), `SalePaymentAppender` (sale_payment/api, delegates to `SalePaymentWriter`), `SaleTotalsApplier` (sale internal) |
| Session→SaleSaveRequest mapping | `SessionToSaveRequestMapper`                                                                                                                                                                                                       |
| REST entry point                | `SaleSessionEndpoint` at `/secured/sale-sessions`                                                                                                                                                                                  |

## 12. Consolidation

Consolidating sales has its own package and README: `consolidation/README.md` covers the line merge, the pending
consolidation session and how sales are selected and generated into one draft. This package supplies what it builds on
(`SaleSessionCopier.copyFromSalesWithSourceReferences`, `SaleSessionValidator`, the session store and the update finalizer).
