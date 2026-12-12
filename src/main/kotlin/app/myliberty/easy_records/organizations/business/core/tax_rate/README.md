# Tax rate

A dated rate of an organization tax type (`orgJurisdictionTaxTypeId`, required).

- `orgTaxTypeCategoryId` is null if and only if the org tax type applies at the transaction level; `TaxRateValidator`
  enforces both directions. A line-item rate names a `taxCategory` (Standard when omitted) that must carry a rate
  (`STANDARD` or `REDUCED`) and resolves to that org tax type's open category row, so the category row always belongs to the
  rate's org tax type. A transaction-level rate that names a category is refused.
- Overlap: a line-item rate may not overlap another rate of the same org tax type, category and equivalent name. A
  transaction-level org tax type has at most one rate open at a time, whatever the names.
- `findActiveRateForDate` returns line-item rates by org tax type and category; `findActiveTransactionRateForDate` returns
  the whole-transaction rate by org tax type. The two never share a rate.
- Ending the last open rate of a category is refused while a default or item override still points at it
  (`requireTaxCategoryStillCovered`); transaction-level rates have nothing pointing at them.
