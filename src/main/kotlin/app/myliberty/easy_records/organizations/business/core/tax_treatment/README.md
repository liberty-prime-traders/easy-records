# tax_treatment

`TaxTreatmentResolver.resolve(taxTypeId, trigger, eventDate)` gives each tax one of three values:

| paid by | price basis | treatment |
|---|---|---|
| `PAYER` | excludes tax | `ON_TOP` |
| `PAYER` | includes tax | `INCLUDED` |
| `BUSINESS` | not used | `BUSINESS_PAID` |

- Paid by comes from the tax type's `tax_type_trigger` row covering the event date; a null return means no
  row covers it and the tax does not apply to the event.
- The price basis comes from `org_default_price_basis` for the trigger's module and direction on the event date.
- A trigger that charges no one (Delivery) has no payer answer, so the value is `INCLUDED` or `ON_TOP` from the basis alone.
- `TaxTreatment.of` rebuilds the value from the two snapshot columns on a tax entry, so a ledger posting reads what was
  recorded, never the current settings.
- Nothing here checks the org's modules. Delivery resolution exists, but no delivery tax finalizer calls it yet.
