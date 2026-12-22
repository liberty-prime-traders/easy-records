# Block period close on unposted work

## How posting works today

Ledger posting is asynchronous. A business write (confirming a sale, recording a delivery, upserting
an opening balance) commits its own document, then publishes a `TransactionEvent` via
`ApplicationEventPublisher`. `TransactionEventProducer` sends it to Kafka on
`@TransactionalEventListener(AFTER_COMMIT)`. Two consumer groups pick it up
(`ConsumerGroups.Transaction.all` — `inventory-group`, `accounting-group`), and an accounting
processor eventually calls `LedgerPostingService.post`, which writes a `ledger_entry_group` and
patches account running balances.

So a committed document and its ledger entries are separated by a Kafka round trip. If a processor
throws, `TransactionEventConsumerSupport` marks the `event_processing_log` row `FAILED` and publishes
to a DLT; `EventProcessingLogSweeperJob` (cron `0 */5 * * * *`) retries `FAILED` rows via
`EventRetryService`.

Documents live in location schemas (sale, purchase, supplier payment); `opening_balance` and the
ledger itself are org-scoped. `LedgerSourceType` enumerates what posts.

## The defect

`PeriodCloseValidator.assertCanClose` checks only three things: the period is not already closed, it
has ended, and (for year-end) no sibling period is still open. Nothing checks whether the period's
documents have actually posted. So:

1. An event dated Jan 31 fails and lands in the DLT.
2. The sweeper retries it every five minutes; nothing leaves `FAILED` except success, and there is no
   retry cap.
3. Feb 1: January closes legitimately.
4. Every retry now fails `LedgerPostingService`'s `findOpenForDate(Jan 31)` — permanently, because
   `FiscalPeriodService` has no `reopen`.

The document is committed, the ledger entry never exists, and the books are wrong with no path to
correct them in-app.

Posting dates themselves are fine and need no work: a DLT replay resends the original event bytes,
and reissue rebuilds the date from the source row's `createdOn`, so a retry days later still posts to
the original date.

## Invariant to enforce

Every posting-worthy document dated in the period has a matching `ledger_entry_group`.

## `pending_posting` table

A row is written when a posting-worthy document is created, and cleared when its ledger group is
written. Close and the UI query outstanding rows directly, so neither has to scan source documents.

The row is written **in the same transaction as the document**, so a committed document cannot exist
without one. That is what makes this reliable where anything keyed on published events is not: a
Kafka send that failed, or an `AFTER_COMMIT` listener that never ran, still leaves the document and
its pending row.

Org schema, since rows span locations. Identity is
`(source_type, source_reference_number, location_id)`, matching `ledger_entry_group`. Reference
numbers are generated from per-schema sequences, so they are not unique across locations within an
org — hence the location in the key. `location_id` is null for org-level rows, and Postgres treats
every NULL as distinct in a unique constraint, so this needs two partial unique indexes rather than
one constraint: one `WHERE location_id IS NOT NULL`, and one on
`(source_type, source_reference_number)` `WHERE location_id IS NULL`. `ledger_entry_group` already
does exactly this, for the same reason.

Other columns: `source_document_id` (UUID — what `event_processing_log` keys on, so a row can be
joined to its event for the failure reason and remedy), `posting_date`, amount for triage, and a
status distinguishing outstanding from abandoned, since an abandoned row must not block close.
Cleared rows are pruned so the table stays a small work queue; `ledger_entry_group` already records
when something posted, so no history is lost.

Standard `rtss-db` conventions: `TableNames` constant, `TableName` entry at
`SchemaLevel.ORGANIZATION`, registry entry, reference-number sequence. No audit table.

## Writing the row without relying on discipline

If each write path inserted its own row, one missed path would make that document type invisible to
the guard, silently and permanently. Instead, insert from a single
`@TransactionalEventListener(BEFORE_COMMIT)` over a new `PostableEvent` contract declaring
`ledgerSourceType`, `ledgerSourceReferenceNumber` and `postingDate`. `BEFORE_COMMIT` matters: the
business transaction is still open, which is what makes the row atomic with the document.

The contract has to be a subset of `TransactionEvent`, not the base type — an event consumed only by
an inventory processor would produce no ledger entries and must stay outside it, or it would create
a pending row that never clears. Today every `TransactionEvent` has an accounting processor (the stock
transfer events included: dispatch, receipt completion and cancel each post), so no event is
inventory-only yet, but one can be added. The same applies to an event that posts nothing for some
values: a zero-cost stock transfer posts no ledger group, so its row must be cleared or never written
when the amount is zero. Events currently name these fields inconsistently
(`saleReferenceNumber`/`dateSold`, `ledgerSourceReferenceNumber`/`postingDate`,
`deliveryReferenceNumber`/`deliveredAt`, `dispatchReferenceNumber`/`postingDate`), so unifying them is
part of the work. The payoff is that a new postable event cannot compile without supplying them.

`LedgerPostingService.post` clears the row, in the same transaction as the group insert. It already
holds `sourceReferenceNumber`, `sourceType` and `sourceLocationId`.

## The close guard

`assertCanClose` additionally refuses while outstanding `pending_posting` rows exist with
`posting_date` inside the period. That is an indexed lookup, cheap enough to run inline.

**Open decision — whether close stays synchronous.** The cheap guard removes any need to make it
asynchronous, but the closing work itself (year-end balance transfers across every account) may still
warrant a job. If it becomes event-driven, note two things: the request event would be org-level, so
`org-event-processing-log.md` has to land first or it will fail silently; and `closedBy` must travel
on the event, because a consumer has no user session. That means `close` taking `closedBy` as a
parameter rather than reading `SessionContextProvider.getUserId()` — two call sites, both in
`FiscalPeriodEndpoint`, plus `YearEndCloseService.close`, which reads the session separately.

Being blocked by outstanding rows is a business outcome, not a transport state: add no
`EventProcessingLogStatus` value for it. `EventProcessingLogStatus` describes whether a consumer
group handled an event; the reason a close did not happen belongs to the fiscal period and the
pending table. The operator clears the outstanding work and requests close again.

## Reconciliation scan

Add a slow audit job that scans source documents for anything lacking a `ledger_entry_group`, and
reconciles it against `pending_posting`. This is not in the close path — its job is catching drift:
a row wrongly cleared, or a document created by a path that publishes no event at all.

Shape it as per-domain providers in the `OrgDataSeeder` style (a bare interface, Spring collecting
implementors), because each domain owns its own definition of posting-worthy — a draft or discarded
sale is not unposted, a confirmed one is. Location-scoped providers run per location via
`LocationService.getAllLocationDtos()` + `SessionContextProvider.initLocation`, as
`CatalogEventHandler` already does.

Keep it separate from `EventProcessingLogSweeperJob`, which is transport recovery keyed on log status
and runs every five minutes — a multi-location document scan does not belong on that cadence.

## Abandoning an event that can never succeed

Some failures are permanent: an event whose target account has since been deactivated will throw on
every retry, so the sweeper retries it forever and its pending row blocks close indefinitely.

`EventProcessingLogResolutionType` offers only `DLT_REPLAY`/`REISSUED`/`RACE_LOST`, and the endpoint
exposes only `retry`, which is precisely what cannot help. Add a terminal resolution plus an endpoint,
following `markRaceLost`'s shape — status `PROCESSED` with a resolution type, which removes the row
from `RETRYABLE_STATUSES` without introducing a status. Mark the `pending_posting` row abandoned at
the same time so it stops blocking, and alert on the resolution rather than leaving it behind a
`log.warn`.
