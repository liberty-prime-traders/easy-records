# Org tax type category

One dated row per organization tax type and tax category (`TaxCategory`). It is the organization's copy of the supported set in the
tax type's code definition (`TaxTypeDefinitions`): organizations never add or remove rows.

A tax type that applies at the transaction level has no categories: its supported set is empty and it gets no rows here,
no default row. A category describes how an item is treated, and a whole-transaction tax has
no items to tell apart.

- Rows are created with the org tax type (`OrgJurisdictionTaxTypeService.createAll`, one per supported category, starting
  with the tax type) and by the admin data fix for existing org tax types. Creation is
  idempotent (`syncWithSupportedTaxCategories`, one read of the open category rows for all org tax types): a category that already has an open row is skipped, and a
  partial unique index allows one open row per org tax type and category. A failing organization is logged and re-run from
  the admin data fix button.
- Two things reference a row: `org_tax_type_default_category` and per-item overrides that product folders own (tax rates
  join later). The default domain exposes a `TaxCategoryReferenceCounter` with its
  `TaxCategoryReferenceKind` (`DEFAULT`, `OVERRIDE`); each product folder's `ItemTaxCategoryLookup` reports its own
  `OVERRIDE` count and its item noun. `TaxCategoryReferences` sums them, so this domain holds no knowledge of the
  referencing domains and core never names products.
- `TaxCategory.label` is the one place category wording lives. Screens and messages say "Tax Category".
- Categories follow the code definition. `syncWithSupportedTaxCategories` also closes the open row of a category the
  definition no longer supports, the day before today (its start date when that is later). It refuses the whole sync, closing
  nothing, when any such row still has a current or future default or override (`TaxCategoryReferences.summarize` across all
  kinds), so a default never points at a closed category.
- Fetcher (`OrgTaxTypeCategoryFetcher`) is the read side other domains use; `OrgTaxTypeCategoryService` writes and reports.
  The split avoids a bean cycle once `tax_rate` reads categories.
- Endpoint: `GET secured/org-tax-type-categories/all` returns each row with `currentDefault`
  (the category is today's default of its org tax type) and `usedBy`: one noun and count pair per product folder that has
  items on the category, the noun already pluralized by its count (`14 products`, `3 rental units`). Core joins nothing
  product-specific: each product folder's `ItemTaxCategoryLookup` supplies its own noun and count, and a folder that is not
  present contributes nothing. Gated by `Module.TAXES` and organization admin.
