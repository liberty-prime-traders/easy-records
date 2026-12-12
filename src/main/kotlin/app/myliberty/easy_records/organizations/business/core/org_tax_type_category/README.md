# Org tax type category

One dated row per organization tax type and tax category (`TaxCategory`). It is the organization's copy of the platform tax
type's `supportedTaxCategories`: organizations never add or remove rows.

A tax type that applies at the transaction level has no categories: its supported set is empty and it gets no rows here,
no default row and no category on its rates. A category describes how an item is treated, and a whole-transaction tax has
no items to tell apart.

- Rows are created with the org tax type (`OrgJurisdictionTaxTypeService.createAll`, one per supported category, starting
  with the tax type) and when the platform adds a category to the supported set (`TaxCategorySetPropagator`). Creation is
  idempotent (`createMissingCategories`, `syncWithSupportedTaxCategories`): a category that already has an open row is skipped, and a
  partial unique index allows one open row per org tax type and category. A failing organization is logged and re-run from
  the admin data fix button.
- Three things reference a row: `tax_rate` (only STANDARD and REDUCED rows carry rates), `org_tax_type_default_category`,
  and per-item overrides that product folders own. Default and rate domains expose a `TaxCategoryReferenceCounter` with its
  `TaxCategoryReferenceKind` (`DEFAULT`, `OVERRIDE`, `RATE`); each product folder's `ItemTaxCategoryLookup` reports its own
  `OVERRIDE` count and its item noun. `TaxCategoryReferences` sums them, so this domain holds no knowledge of the
  referencing domains and core never names products.
- Refusal texts are built in `TaxCategoryMessages` from typed summaries: one phrase per kind with singular/plural by count,
  joined with commas and "and". Localizing means changing that one class. Screens and messages say "Tax Category".
- Offered categories: ZERO_RATED and EXEMPT always, STANDARD and REDUCED only with a current or future rate of that category.
  Screens that pick a category list only offered ones.
- Platform removal of a category is refused while any organization has a current or future default, override or rate
  referencing its row (`countCurrentOrFutureReferences`, counts per kind, naming each organization). Rows without
  references do not block. On success the platform ends every open row of that category (`terminateOpenCategories`).
- Fetcher (`OrgTaxTypeCategoryFetcher`) is the read side other domains use; `OrgTaxTypeCategoryService` writes and reports.
  The split avoids a bean cycle with `tax_rate`.
- Endpoint: `GET secured/org-tax-type-categories/all` returns each row with `offered`, the current rate, `currentDefault`
  (the category is today's default of its org tax type) and `usedBy`: one noun and count pair per product folder that has
  items on the category, the noun already pluralized by its count (`14 products`, `3 rental units`). Core joins nothing
  product-specific: each product folder's `ItemTaxCategoryLookup` supplies its own noun and count, and a folder that is not
  present contributes nothing. Gated by `Module.TAXES` and organization admin.
