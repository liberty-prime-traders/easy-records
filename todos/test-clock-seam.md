# A clock seam for dates, so cucumber can open an organization in the past

**Status:** Open. Raised while writing delivery and report scenarios that need dates before today
(see `purchase-to-revision-tests/steps-registry.md`).

---

## Why this exists

Fiscal period generation looks forward from the real "today". An organization always starts with one period that begins
today, so any record dated yesterday is rejected ("No open fiscal period for date ..."), and the default accounting
config ends the fiscal year in the month it is created, so that first period is always a year-end period.

Two cucumber workarounds cover this today:

- `@past-fiscal-periods` (`PastFiscalPeriodSeeder`): inserts one open stub period of up to 30 days ending yesterday,
  straight through the repository. It bypasses the service, borrows `createdById` from another row, and leaves two open
  periods in one fiscal year, which no real organization has.
- `@regular-fiscal-period` (`TestHooks`): moves `fiscalYearEndMonth` six months out through the real config endpoint
  before periods generate. This one is close to legitimate.

Neither can test a month-end, a year-end, an older period closing, or anything that depends on the date being something
other than the day the suite runs.

## Proposed direction

Put a `Clock` behind `DateTimes` and let the cucumber harness set it back, open the organization and generate periods as
one would have existed then, then return to the real date.

- `DateTimes.Local.Now.system()/organization()` and `DateTimes.Offset.Now.system()/organization()` are the only callers of
  the current time (58 call sites already go through them), so the seam is four functions.
- The cucumber side already has `TestDates` as its own copy of "today"; it should read the same clock.
- Hibernate `@CreationTimestamp` and any direct `OffsetDateTime.now()` outside `DateTimes` would need a check.

## Open questions

- Production gets a fixed system clock bean; tests get a settable one. Where does the test override live so it cannot
  leak into a deployed profile?
- Kafka consumers run on other threads: the clock must be process-wide, not thread-bound.
- Period generation looks forward only. After setting the clock back, how far forward does the test then need to advance
  so the real "today" has an open period?

## Follow-up when done

- Delete `PastFiscalPeriodSeeder` and the `@past-fiscal-periods` tag; give the backdated delivery and the report date
  range scenarios a real opening date.
- Revisit `@regular-fiscal-period`: open the organization early enough that today's period is ordinary by construction.
- Add month-end and year-end scenarios for delivery posting dates.

## Scenario to add: consolidating a confirmed sale when today has no open fiscal period

Feature: `sale_consolidation_conditions.feature`. This was written first as "A confirmed source cannot be combined once its
fiscal period is closed" and removed, because it cannot be set up today. The only guard is `SaleUpdater.voidConfirmedSales`
(`fiscalPeriodService.requireOpenForDate(voidDate)`); `voidDate` is the day the void is created, not the sale's `dateSold`, so
closing the sale's own past period changes nothing (the replacement scenario, "A confirmed source sold in a closed fiscal
period can still be combined", asserts that). The guard fires only when no open period covers today, and the app refuses to
close a period that has not ended ("Period '...' has not ended yet and cannot be closed").

With the clock seam: confirm a sale, set the clock past the end of its period, close that period, and leave the next one
ungenerated (or closed), then consolidate it with a draft. Expect:

- status 400, error "No open fiscal period for date {{today}}";
- both source sales unchanged (`CONFIRMED` and `DRAFT`), no `SaleVoid` row, the stock reservation of the draft intact.

The last two bullets also prove the guard runs inside the transaction: `voidConfirmedSales` calls
`saleVoidRepository.saveAll` before `requireOpenForDate`, so a missing rollback would leave a `SaleVoid` row behind. Check
that first with a unit test if the seam is a long way off.

## Replacing `src/cucumberTest/kotlin/temp/LedgerMovementQueriesPostgresTest.kt`

The test runs the native queries of `LedgerEntryRepository` (`sumMovementsInRange`, `sumMovementsInRangeForLocation`, the
open-ended account query) on Postgres, with the day-start literal `LedgerMovementReader` builds, because the
`timestamptz[]` cast and `width_bucket` cannot run on H2. Its three cases: a posting lands in the local day it falls on
and the range end is exclusive; a location query keeps only that location's postings; the open-ended account query
buckets every posting from the range start. Readers: `DailyPerformanceService` and `DailyBalancesService`
(`POST secured/daily-business-summary/performance` and `.../balances`). There is no cucumber feature for either yet.

What a feature can prove today: `postedOn` is the start of the posting date in the organization zone
(`LedgerPostingService`), so a posting made for a given date sits exactly on a day boundary, which is the boundary the
test checks. With `@past-fiscal-periods` there are two postable days (yesterday and today), enough for the day-boundary and
exclusive-range-end cases through manual journals dated on each day.

What needs the clock seam: more than two buckets (the third test has three days), and anything that depends on a fixed
calendar. The location case needs a second location in the harness.

Plan: write `daily_business_summary.feature` (performance by day and source, balances walking back from the current
balance) after tracing both services and their request and response shapes; take the two-day cases first, then delete the
Postgres test once the cucumber cases cover its three assertions on the real database. `daily-business-summary-balances.md`
already holds the location questions for balances.

## Scenario that fails depending on the time of day: terminating an organization admin

Feature: `organization_admins.feature`, "Terminating an organization admin ends the admin record and keeps it". It asserts
`Organization_Admin` has `endOn` matching `^{{today}}.*$`. `{{today}}` is the date in the organization's timezone (the
test organization is Africa/Addis_Ababa, UTC+3), but `endOn` is stored as a UTC timestamp, so the prefix match breaks when
the two dates differ: from 21:00 to 24:00 UTC the organization is already on the next day. Seen on 2026-12-01 at
21:21 UTC: expected `^2026-12-02`, actual `2026-12-01T21:21:57Z`.

With the clock seam: fix the clock inside the day (for example midday UTC) so both dates agree and the assertion is
deterministic, or assert the organization-zone date explicitly. Until then it fails between 21:00 and 24:00 UTC. It is the
only feature that matches `^{{today}}` (or `{{tomorrow}}`, `{{yesterday}}`) as a regex against a stored timestamp.
