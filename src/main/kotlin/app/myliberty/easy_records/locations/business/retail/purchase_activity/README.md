# Purchase Activity Package

`purchase_activity` is the append-only audit log for purchase sessions. It mirrors
the sale activity concept for purchases without sharing code or tables with
`sale_activity`, so the session flow can be added or removed without touching
sale domains.

This package is **additive**. Legacy purchase endpoints keep their existing
behavior; only callers that explicitly record purchase activity write rows here.

---

## 1. Public Surface

```
locations/business/retail/purchase_activity/
locations/business/retail/purchase_activity/api/
```

| Class / file                       | Purpose                                                                 |
| ---------------------------------- | ----------------------------------------------------------------------- |
| `PurchaseActivityEntity`           | JPA entity mapped to the per-location `purchase_activity` table         |
| `PurchaseActivityRepository`       | Attach, bounded activity query, recovery marker query, session-ref sequence |
| `api/PurchaseActivityRecorder`     | Writes succeeded rows and `REQUIRES_NEW` failed rows; allocates session refs |
| `api/PurchaseActivityLog`          | Reads bounded, newest-first entries with batched creator names          |
| `api/PurchaseActivityAction`       | Action enum and JPA converter (`PurchaseSession*` actions)              |
| `api/PurchaseActivityOutcome`      | Outcome enum and JPA converter (`SUCCEEDED` / `FAILED`)                  |
| `api/PurchaseFailure`              | Typed refusal carrying a `PurchaseFailureCode` and user-facing message  |
| `api/PurchaseFailureCode`          | Sealed refusal codes grouped by domain area (session, purchase, line, request, unexpected) |
| `api/PurchaseActivityContext`      | Session id, session ref and optional linked purchase id                 |
| `api/PurchaseActivityEntry`        | Read model returned by the activity endpoint                            |
| `api/RecordsPurchaseActivity`      | Annotation naming the default action for an endpoint failure            |

`purchase_activity` does not depend on `purchase_session`. `purchase_session`
depends on `purchase_activity/api`; the entity and repository stay package
internal to persistence access.

---

## 2. Table and Identity

Each location schema owns a `purchase_activity` table registered in the platform
table registry like the other location tables. Rows are scoped to the current
location schema, so a user only reads activity for the location they are signed
into.

Columns:

- `id`, `created_on`, `created_by_id`, and the standard reference-number columns
  from the shared entity base.
- `purchase_id` - the linked purchase once a session is saved as a draft or
  ordered; nullable while the session is unsaved.
- `session_id` - the purchase session id, retained after the session ends.
- `session_ref` - a monotonically allocated session reference copied from the
  session, so a session's rows can be grouped even when `session_id` is not
  available to the caller.
- `action`, `outcome` - stored by code through the enum converters.
- `failure_code`, `failure_message` - populated for failed rows only.
- `details` - optional JSON object of structured values for succeeded rows.

`purchase_id` is updatable only by the bulk attach query; normal entity saves do
not rewrite it.

---

## 3. Recording Rules

`PurchaseActivityRecorder.recordSucceeded` runs in the caller's location
transaction unless a caller starts one:

- When the context has a `purchaseId`, it first attaches every earlier row for
  the session that has no purchase id yet (`attachPurchaseToSessionRows`). This
  binds the session's start, header and line rows to the purchase created on the
  first draft save or order.
- It then inserts one `SUCCEEDED` row with the context's `purchaseId` (or null
  while unsaved) and optional `details`.

`recordFailed` uses `REQUIRES_NEW`, so a failed attempt is still recorded when
the caller's transaction rolls back. It stores the failure code and the
user-facing failure message, with null details.

`allocateSessionRef` pulls the next value from
`seq_purchase_activity_session_ref` in the location schema. A session asks for
one the first time it records activity and keeps it for later rows.

Refusals use `PurchaseFailure`, not generic exceptions, so the activity aspect
can classify them without parsing message text. `PurchaseFailureCode` is sealed
and grouped into session, purchase, line, request and unexpected categories;
the enum code (for example `LIN03`) is stored in `failure_code` while the
exception message is stored in `failure_message`.

---

## 4. Reading and Recovery

`PurchaseActivityLog.entriesFor(sessionId, purchaseId, limit)`:

- Bounds `limit` to `1..500`, default `200`, using a `PageRequest`.
- Fetches rows for the session and its linked purchase in one JPQL query,
  ordered by `createdOn desc, referenceNumber desc`; a row that matches both
  the session and the purchase is returned once.
- Loads creator full names in one batch for all rows, so activity lists do
  not issue one user lookup per row.

The same log exposes two recovery lookups used after a committed save whose
store update failed:

- `draftPurchaseIdOfSession(sessionId)` - the purchase id of a succeeded
  `DRAFT_SAVED` row for the session.
- `orderedPurchaseIdOfSession(sessionId)` - the purchase id of a succeeded
  `PURCHASE_ORDERED` row for the session.

Both queries return distinct purchase ids so callers can decide whether to
rebuild the session from the committed draft or refuse a duplicate order. If a
session matches more than one purchase for the same recovery marker, the lookup
is refused with `AMBIGUOUS_RECOVERY` instead of guessing one.

---

## 5. Actions

| Action               | Code   | When it is recorded                                        |
| -------------------- | ------ | ---------------------------------------------------------- |
| `PURCHASE_STARTED`   | `PSTR` | A new unsaved session is created                           |
| `PURCHASE_OPENED`    | `POPN` | An existing session or saved draft is loaded               |
| `PURCHASE_COPIED`    | `PCPY` | A session is copied from an existing purchase              |
| `SESSION_ABANDONED`  | `PABN` | An unsaved session is discarded                            |
| `DRAFT_SAVED`        | `DRFT` | A session creates or updates a purchase draft              |
| `PURCHASE_ORDERED`   | `PORD` | A session creates or converts a purchase order             |
| `HEADER_UPDATED`     | `HDRU` | Session header fields are changed                          |
| `LINE_ADDED`         | `LADD` | A session line is added, including from barcode scans      |
| `LINE_UPDATED`       | `LUPD` | A session line is changed, or a line request is refused    |
| `LINE_REMOVED`       | `LRMV` | A session line is removed                                  |

Successful mutations record the specific action that succeeded. A refused
request records its endpoint's default action (for example a refused line
request records `LINE_UPDATED`) with outcome `FAILED` and the typed failure
code. A refused request never stores the rejected session state.

---

## 6. Tests

Unit tests live under
`src/test/kotlin/app/myliberty/easy_records/locations/business/retail/purchase_activity/`:

- `PurchaseActivityRecorderTest` - succeed/fail writes, purchase-id attach order,
  `REQUIRES_NEW` behavior, session-ref allocation.
- `PurchaseActivityLogTest` - bounded page size (default, maximum and
  minimum), first-page request, mapped entry shape, batched creator lookup and
  recovery markers.

Cucumber coverage lives in
`src/cucumberTest/resources/features/locations/retail/purchase_session/` and
checks stored `purchase_activity` rows for successful and refused actions,
purchase-id attachment on first save, and bounded activity responses against a
real schema.
