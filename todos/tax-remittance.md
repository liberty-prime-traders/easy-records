# Tax remittance expense: implementation prompt

You are working in `retail-software-solution` (Kotlin, Spring, PostgreSQL). Implement a way to record paying a tax to its authority so that the ledger shows the tax as no longer owed. The work has two parts: a prerequisite change to the expense liability accounts (Part 1), then the remittance itself (Part 2). Read the READMEs first, then the code, and do not start editing until the "Verify first" section is answered.

## Conventions

- Business logic lives in the service layer, not in the database. No triggers or DB functions.
- Schemas are edited in place. No migration-safe changesets are needed.
- No cross-schema foreign keys.
- Read the README of a package before its code, whenever one exists.
- Update the affected READMEs in the same change.

## Read first, in this order

1. `cross_tier/expense/README.md`
2. `organizations/business/expense_type/README.md`
3. `organizations/business/org_expense/README.md`
4. `organizations/business/account_selection/README.md`
5. `organizations/business/ledger/README.md`
6. `organizations/business/account/README.md`
7. `org_jurisdiction_tax_type` has no README. Read `api/OrgJurisdictionTaxTypeDto.kt`, `api/OrgJurisdictionTaxTypeFetcher.kt`, `TaxAccountsValidator.kt` and `TaxAccountReferenceProviders.kt`.
8. `ledger/processors`: `ExpensePostingRequests`, `ExpenseLiabilityAccount`, `ExpenseRecordedAccountingProcessor`, `ExpensePaymentRecordedAccountingProcessor`, `SupplierPaymentAccountingProcessor`, `SaleTaxLedgerEntriesBuilder`.
9. `account/api/SystemAccount.kt` and `opening_balance/OpeningBalanceAccountValidator.kt`.
10. `cross_tier/expense/operation/ExpenseRowResolver` and `ExpenseOperations`.

## Why

Sales credit a tax payable leaf account (for example `TOT Payable 2.2.1`) through `SaleTaxLedgerEntriesBuilder`. The tax cost was already recognized at sale time, through `TAX_EXPENSE`, `GROSS_SALES`, or the customer. Paying the tax must therefore clear the payable and must not touch any expense account:

| Account                               | Debit  | Credit |
|---------------------------------------|--------|--------|
| Tax payable leaf for that tax         | amount |        |
| Payment method account (cash or bank) |        | amount |

## Part 1: split non-trade payables out of `TRADE_PAYABLES`

Today `ExpenseLiabilityAccount.forExpenseAccount` credits `WAGES_PAYABLE` for `WAGES_EXPENSE` and `TRADE_PAYABLES` for every other expense. `TRADE_PAYABLES` is also the credit side of purchase deliveries and contact opening balances, and the debit side of supplier payments. Rent, utilities, repairs and unpaid tax remittances owed to contacts are not trade debt, and they blur the supplier-debt figure.

- Add `SystemAccount.OTHER_PAYABLES` ("Accrued Expenses Payable"), a `LIABILITY` under `ACCOUNTS_PAYABLE`.
- `ExpenseLiabilityAccount` maps: `WAGES_EXPENSE` to `WAGES_PAYABLE`; the stock-related accounts to `TRADE_PAYABLES`; everything else to `OTHER_PAYABLES`. Default for "stock-related": `INBOUND_FREIGHT` and `OUTBOUND_FREIGHT`. Confirm with the user (see Open decisions).
- Add `OTHER_PAYABLES` to `OpeningBalanceAccountValidator.subledgerControlAccountCodes`, since expenses with a payee contact drive it. `WAGES_PAYABLE` is not in that set today. Check whether that is the same gap and report it. Do not change it unasked.
- Supplier payments stay on `TRADE_PAYABLES`. They are for purchases only (confirmed by the user). A separate design for offsetting one debt against another is out of scope.
- **Snapshot the liability account on the expense row (decided).** Today the liability is derived at posting time from the row's `expense_account_code`, so changing the mapping would split an already-incurred, still-unpaid expense across two accounts when it is later paid. Store it at record time instead, like `expense_account_code` and the payment method account already are:
    - Add `liability_account_code` (`nullable = false`, `updatable = false`) to `ExpenseBase`, the mapped superclass shared by the location and org expense tables.
    - Compute it once, at record time, with `ExpenseLiabilityAccount.forExpenseAccount`. Nothing else calls that function afterwards.
    - Carry it through `ExpenseDtos`, `ExpenseDtoMapper`, `ExpenseEvents`, all four expense events (`ExpenseRecordedEvent`, `ExpenseVoidedEvent`, `ExpensePaymentRecordedEvent`, `ExpensePaymentVoidedEvent`), and the four processors. `ExpensePostingRequests` takes the liability account as a parameter and stops deriving it.
    - Reissue handlers re-publish from rows, so they pick up the snapshot with no extra work.

## Part 2: tax remittance

### Decisions (locked)

- **Org tier only**, like `STOCK_TRANSFER`. Payable accounts, tax types, payment methods and contacts are all org-level.
- **Non-recoverable taxes only.** A tax type with a `recoverableAccountCode` is rejected with a clear message, for example "VAT is recoverable; remittance for recoverable taxes isn't supported yet". Netting the payable against the recoverable account is a later follow-up.
- **The user chooses the tax, not the account.** The debit account is derived from the chosen org jurisdiction tax type's `payableAccountCode`. No account picker is exposed.
- **Built on the expense flow**, not a new entity. Reuse voids, payment-method account copying, fiscal period checks, event reissue and search.
- **Payee is a `GOVERNMENT` contact.**
- **The paid tax is recorded.** `source_reference` is the tax type's `referenceNumber`, so "all remittances for this tax" is the existing `by-source` read and `sourceReferences` search filter.
- **An inactive tax type is still allowed.** Arrears can be owed after a tax is deactivated.
- **Settlement is not forced.** The remittance follows the expense flow's default: it can be recorded and paid together, or paid later. While unpaid, the amount rests in `OTHER_PAYABLES` and in the authority's subledger.

### Types
- Add `ExpenseSourceType.TAX_REMITTANCE`.
- Add `SystemExpenseType.TAX_REMITTANCE`:
    - `eligiblePayeeTypes = {GOVERNMENT}`
    - `eligibleSourceTypes = {TAX_REMITTANCE}`
    - no fixed expense account. `expense_type.expense_account_code` is currently `nullable = false`, so make it nullable for this type, or use an explicit marker. Pick one and document it.
- Exclude `TAX_REMITTANCE` from `OTHER_OPERATING`'s eligible source types, as `WAGES` already is.
- Custom types created by an admin must not be able to list `TAX_REMITTANCE`. `ExpenseTypeValidator` currently only checks the sets are non-empty. Check whether `WAGES` has the same gap, and if so, close both.

### Request and resolution
- Request fields: tax type reference, `GOVERNMENT` payee, amount, expense date, and optionally a payment method to settle in the same transaction.
- A source-document gate for this source type:
    - the tax type exists
    - `recoverableAccountCode == null`
    - the status may be `INACTIVE`
- Resolve `expense_account_code` from `OrgJurisdictionTaxTypeFetcher` (`payableAccountCode`) at record time and copy it onto the expense row, as every expense already does with its type's account. Do not accept an account from the client.
- Set the expense's `source_reference` to the tax type's `referenceNumber`.

### Posting (no processor change expected beyond Part 1)
The event already carries `expenseAccountCode`, so `ExpensePostingRequests.incur` and `settle` should work with the Part 1 mapping:

| Event | Debit | Credit | Payee subledger |
|---|---|---|---|
| Expense recorded | tax payable leaf | `OTHER_PAYABLES` | payable column +amount |
| Payment recorded | `OTHER_PAYABLES` | payment method account | receivable column +amount |

Recorded and paid together, `OTHER_PAYABLES` and the subledger net to zero. Recorded and left unpaid, the tax payable leaf falls and the debt rests in `OTHER_PAYABLES` and the authority's subledger. Voids mirror this and restore the payable.

## Verify first (do not assume)

Report your findings before editing:

1. Does `ExpenseRowResolver` or any posting or reporting code assume the expense row's account is an `EXPENSE`-type account?
2. How is the source-document gate pattern implemented per tier (`ExpenseTier.lockSourceDocument`, the `OrgExpenseService` gates)? Where does a tax-type gate fit?
3. `ArchitectureTest` isolation rules: is a dependency from `org_expense` on `org_jurisdiction_tax_type` allowed, or does it need an `api/` seam?
4. Can two org tax types share one `payable_account_code`? `TaxPayableAccountUsageProvider` returns a list per account, which suggests yes. Is there a uniqueness rule? This is why the tax type reference is stored on the row and is not recoverable from the account alone.
5. Does the expense search summary (`byExpenseType`) include these rows in expense totals? Report the effect, do not change it.
6. How do `by-source` reads behave for a source that accumulates remittances indefinitely? The README says it is unpaged by design for about ten expenses per document.

## Open decisions (ask, don't assume)

- **Which expense accounts stay on `TRADE_PAYABLES`.** Default proposal: inbound and outbound freight only.
- **Overpayment.** Remitting more than the leaf's balance leaves a debit balance, which `AccountResponseBuilder` flags as irregular. Allow, warn, or reject?

## Out of scope

- Recoverable taxes (net-of-recoverable VAT posting)
- Location-tier remittance
- Tracking which filing period a payment covers (the running balance is enough for now)
- Aging of uncleared tax payable
- Offsetting one debt against another (separate design)
- The contact privacy and permission design (separate task)

## Tests

- Remittance against a non-recoverable tax debits that tax's payable leaf; settled together, `OTHER_PAYABLES` nets to zero and the payment method account is credited.
- An unpaid remittance leaves `OTHER_PAYABLES` and the authority's subledger carrying the amount, and `TRADE_PAYABLES` is unchanged. A later payment clears both.
- The payable leaf's running balance falls by the amount. A partial payment leaves the remainder.
- A recoverable tax type is rejected with the specific message.
- An inactive tax type is accepted.
- A non-`GOVERNMENT` payee is rejected.
- The client cannot supply an account.
- `OTHER_OPERATING` and custom types reject `TAX_REMITTANCE`.
- A void restores the payable balance and reverses the subledger.
- `by-source` and `sourceReferences` search return the remittances for one tax type.
- Part 1: wages still credit `WAGES_PAYABLE`; freight still credits `TRADE_PAYABLES`; rent and utilities now credit `OTHER_PAYABLES`; purchase deliveries and supplier payments are unchanged.
- Snapshot: an expense recorded under one mapping and paid after the mapping changes still settles against the account it was incurred in. A void and a payment void do the same.
- Reissued events carry the stored `liability_account_code`.
- Seeding is idempotent and existing orgs receive the new system account and system type through the seed-defaults call.
