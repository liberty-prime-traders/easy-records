# sale_payment_intent

A payment taken on a DRAFT sale session that has not been posted to the sale yet. An intent is not money: it writes
nothing to `sale_payment`, the ledger or a subledger. It exists so a payment survives the loss of the Redis session.

## Lifecycle

`status` moves only from `PENDING` to `CONFIRMED` or from `PENDING` to `CANCELLED`
(`SalePaymentIntentStatus.canMoveTo`). Rows are never deleted. Any other move fails with `PIN01`.

| Event                                              | Effect                                                                    |
|----------------------------------------------------|---------------------------------------------------------------------------|
| Payment added to a DRAFT session                   | The session saves a draft if it has none, then a `PENDING` row is written |
| Staged payment removed from the session            | `CANCELLED`, reason `REMOVED_IN_SESSION`                                  |
| Payment added for a named customer, or customer changed from walk-in to a named one | The draft saves and the staged payments post at once; their rows become `CONFIRMED` |
| Draft saved for a named customer                   | Any staged payments post as `sale_payment`; their rows become `CONFIRMED` |
| Walk-in draft saved                                | Nothing posts; rows stay `PENDING`                                        |
| Sale confirmed                                     | Every payment posts; their rows become `CONFIRMED`                        |
| Draft sale discarded (`SaleUpdater.voidSale`)      | Every `PENDING` row of the sale becomes `CANCELLED`, reason `SALE_VOIDED` |
| Session abandoned                                  | No change; the draft keeps its `PENDING` rows                             |

A payment added to a CONFIRMED session posts at once and writes no intent.

## Rules worth knowing

- Rows belong to the sale (`sale_id`). `session_ref` names the session that wrote the row and matches
  `sale_activity.session_ref`. A reopened draft gets a new session ref, so lookups use `sale_id`.
- `session_payment_key` is the payment's `SessionIdentity` key. `(session_ref, session_payment_key)` is unique, so a
  retried request returns the row it already wrote (`record`). `SalePaymentAppender` echoes the same key as the
  `clientKey` of each posted payment, which is how `confirmPosted` links an intent to its `sale_payment`.
- Reopening a draft rebuilds its `PENDING` rows as staged session payments under the same key
  (`SaleSessionLoader.pendingIntentPayments`), so removing one finds its row.
- A staged payment with no row (added before intents existed) is not an error: `cancelIfRecorded` and `confirmPosted`
  skip it.
- `listPendingForLocation` feeds the open-cash report. It has no endpoint yet.
- Transitions load the row with a pessimistic lock, so a remove racing a confirm cannot resolve the same row twice.
