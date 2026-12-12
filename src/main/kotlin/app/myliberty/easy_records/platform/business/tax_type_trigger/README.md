# tax_type_trigger

A platform tax type applies to an event only while it has a `tax_type_trigger` row covering the event date. Rows replace
the old `tax_type.tax_triggers` set (the column stays, nullable, until a later changeset drops it).

- A row is never changed, only ended. `TaxTypeTriggerUpdateDto` carries an end date and nothing else, and the service
  refuses an update once the row has an end date.
- A change is a new row. If it overlaps an open row of the same tax type and trigger that started earlier, the service
  ends that row the day before the new start date. Any other overlap is refused (a closed row, or an open row that
  starts on or after the new start date).
- `paid_by` is required when `TaxTrigger.chargesSomeone()` (direction `OUTPUT`) and must be null otherwise.
  `PAYER`: whoever is charged pays the tax; it is part of what they pay, included or on top. `BUSINESS`: the business pays
  it itself and the payer never sees it, as with TOT.
- `TaxTrigger` carries its `owningModule` and `direction`. Org-facing lists show only triggers whose module the org
  holds; calculation, recording and ledger posting never check the module.
- Existing tax entries are never rewritten; they snapshot the answer they were calculated with.
- Messages are plain strings. The message-key mechanism the brief mentions (addendum 6) does not exist in this repo.
