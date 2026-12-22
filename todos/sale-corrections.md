# Sale corrections

**Status:** Open.

## `Amendable<T>` abstraction
Medium priority. After the sale correction flow and the purchase correction flow are both implemented, extract a shared abstraction. This avoids redesigning the pattern a third time for supplier payments and customer payments.

## Payment delta on sale correction
Deferred. When a corrected sale has a lower total and the customer already paid in full, the subledger goes negative, signalling a refund obligation. Needs a process to surface that balance and settle it into an actual refund payment record.
