# sale_session/payment

What happens to a payment on a session. `api/SaleSessionPaymentHandler` is the entry point and delegates here, the way
`api/SaleConsolidationHandler` delegates to `consolidation/`.

| Class                           | Owns                                                                               |
|---------------------------------|------------------------------------------------------------------------------------|
| `SessionPaymentAdder`           | Adding a payment: posted at once on a CONFIRMED sale, staged with an intent on a draft |
| `SessionPaymentRemover`         | Removing a staged payment (cancels its intent) or voiding a posted one            |
| `StagedPaymentPoster`           | The one rule for when staged payments post                                          |
| `SessionPaymentActivityRecorder`| The `PAYMENT_ADDED` / `PAYMENT_REMOVED` activity rows                              |

## Rules worth knowing

- `StagedPaymentPoster.postStagedPayments` is the only place that decides when staged payments post. A named
  customer's post as soon as they exist, by saving the draft; a walk-in's wait for the confirm. The payment handler
  and the header handler (a customer chosen after walk-in payments were taken) both call it.
- The intent of a new payment is written through the `attachSaleToPaymentIntents` callback, because it needs the sale
  id that the first draft save creates, and it must exist before the posted intents are confirmed.
- `SessionPaymentAdder.add` refuses a payment method whose `acceptedAtPointOfSale` is false, before either path runs, with
  `PAY15`. The flag is set on the payment method and the check covers both the draft and the confirmed-sale paths.
- See `sale_payment_intent/README.md` for the intent lifecycle.
