instructions.md
CLAUDE.md
esr-integration-tests.md

# Reduce Tax Triggers to Three

**Status:** Proposed.

---

## Why this exists

`TaxTrigger` has eight values, but only `SALE` is read anywhere (`SaleTaxFinalizer`, the `TaxTrigger.SALE !in taxType.taxTriggers` filter). The rest are stored and validated as non-empty, then ignored:

- `SALE_VOID` does not gate anything. `finalizeTaxForVoid` reverses every original `SALE` tax row regardless of the tax type's triggers.
- `SALE_RETURN`, `CREDIT_NOTE`, `PURCHASE_RETURN`, `WRITE_OFF` and `STOCK_ADJUSTMENT` have no consumers. Returns, credit notes, write-offs and purchase returns do not exist in the repo (code or migrations).

A reversal has to undo exactly what was posted, so it cannot be an independent choice from the original trigger.

## Decision

```
SALE        // void and return reverse the original rows
DELIVERY    // purchase return reverses the original rows
ADJUSTMENT  // write-offs are an adjustment reason, not a trigger
```

- Void and return are both reversals of the original `SALE` tax rows at the original rate. The only difference is that a return is scaled to the returned lines or quantity and dated later.
- `CREDIT_NOTE` is dropped. A return covers goods back plus money back. A money-only credit note is decided when that flow is built.
- `STOCK_ADJUSTMENT` becomes `ADJUSTMENT`, and `WRITE_OFF` is folded into it.

### Rejected alternative

Keep the dependent values with an `implies` map (`SALE` implies `SALE_VOID` and `SALE_RETURN`) and have validation reject a set like `{SALE_RETURN}` without `SALE`. Only worth it if a user may ever want to tax sales but not returns. Re-adding a value later is cheap, so removal wins.

## What other systems do

None of them has a per-tax-type set of triggers for reversals. A tax is scoped to a transaction family and the reversal copies or inherits the original's tax setup.

- **Odoo:** one tax with a separate "Distribution for Invoices" and "Distribution for Refunds" controlling tax lines and tags ([docs](https://www.odoo.com/documentation/18.0/applications/finance/accounting/taxes.html)).
- **SAP:** tax is determined per document by pricing procedure and condition records. Returns can use a different procedure. The usual advice for referenced returns is to copy pricing from the original invoice so the original tax is kept ([SAP Community](https://community.sap.com/t5/application-development-and-automation-discussions/returns/m-p/10148929)). Forum answers, not official docs.
- **Avalara:** a document type (`SalesInvoice`, `ReturnInvoice`, `PurchaseInvoice`, ...) is a parameter on each calculation call ([pyavatax listing](https://pyavatax.readthedocs.io/en/latest/api.html)). Not a per-tax-type switch. How `ReturnInvoice` changes the calculation was not found.
- **ERPNext:** nothing found on how returns pick up tax.

The research was thin. It supports the reduction but does not prove it.

## Work

- `TaxTrigger` enum: reduce to the three values above.
- Edit the `tax_type` changeset in place (app is prelive, no backfill) and any seeded rows that store the old codes (`SALV`, `SALR`, `CRN`, `PURR`, `WTO`, `STKAD`).
- `TaxTypeService` non-empty validation stays as is.
- `locations/business/sale/README.md:446` mentions `TaxTrigger.SALE`; check it still reads correctly.
- Sibling repo `retail-software-solution-ui`: update its copy of the enum and any trigger pickers or labels.
- Unrelated and untouched: `TaxSourceType` is a separate enum used by tax-entry rows and keeps its own `SALE_VOID`.

## Open points for when returns are built

- A return pro-rates the original tax. With cents rounding, several partial returns plus a final one must sum to the original tax, so the last return takes the remainder.
- Whether a money-only credit note needs its own trigger or document type.
- Whether `SALE_VOID` tax rows and return tax rows share `TaxSourceType.SALE_VOID` or get a new source type.
