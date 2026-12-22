# Daily business summary: balances todos

## Permissions for `balances`

`balances` returns organization-wide cash, receivables, payables and net worth to any session that passes
`CHART_OF_ACCOUNTS`, including location sessions. Add real permissions for it; keep the check declarative on the
route (`@PreAuthorize`), not inside `DailyBalancesService`.

## Location-scoped balances

`balances` is organization-wide because `account.current_balance` carries no location. Supporting location
sessions means giving balances a location dimension. Two routes were weighed:

- **Balances table (preferred when locations are supported).** A `(account_code, location_id)` running balance,
  with a null location for organization-level postings, updated by `LedgerPostingService` in the same transaction as
  the entries. `DailyBalancesService` then starts its backwards walk from the location's row, and the movements read
  gains a location-filtered variant (as `sumMovementsInRangeForLocation` does for performance). The account tree,
  `AccountRepository.incrementBalance` and the year-end transfer all assume one balance per account and need review.
- **Recompute from the ledger.** Sum all of a location's entries per account in place of `current_balance`. No schema
  change, but it reads the location's whole history on every call, needs an index on
  `ledger_entry_group(source_location_id, posted_on)`, and has nothing to reconcile against.

Either way, entries with a null `source_location_id` (opening balances, organization-level expenses) belong to no
location, so a location's balances will not sum to the organization's. The UI has to say so.

## Reconcile `current_balance` with the ledger

Closing balances are `current_balance` minus later movements, so any `current_balance` write without a matching
ledger row shifts every historical day. Add a check comparing each account's `current_balance` with its signed ledger
sum, as `SubledgerBalanceReconciliationJob` does for contacts.
