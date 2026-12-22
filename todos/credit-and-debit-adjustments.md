# Credit and debit adjustments

**Status:** Open. High priority.

## `CREDIT_ADJUSTMENT` entity
Separate from `sale_note`. A discretionary balance reduction on a customer account with no linked sale or invoice. Not a credit note in the legal sense. Needs its own entity, flow and ledger pattern.

- No `sale_id`, no lines
- Posts to the `CREDIT_ADJUSTMENTS` account
- No tax entries
- Subledger: reduce `receivableAmount` by the amount
- Consider: expiry, redemption tracking, voiding

## Goodwill credit upper bound per org
Deferred. `CREDIT_ADJUSTMENT` has no enforced upper bound once built. Consider a configurable per-org limit.

## `DEBIT_ADJUSTMENTS` account
Deferred until a use case arises. `SALE_DEBIT` currently posts to `SALES_REVENUE`. If a `DEBIT` type without a sale reference is needed (mirror of `CREDIT_ADJUSTMENT`), add a dedicated `DEBIT_ADJUSTMENTS` contra account.
