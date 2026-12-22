# Org tax type default category

The dated default `TaxCategory` for each organization tax type. Rows form a timeline per `orgJurisdictionTaxTypeId`:
at most one row has a null `endDate`: the last row of the timeline, which can still be scheduled (`FUTURE`). Every
earlier row is closed, and `status` says which row is in force today.

For tax types that do not classify supplies the VAT way, the category only selects which dated rate applies, or none. Do not
present the values as legal categories.

- A tax type that applies at the transaction level has no default: no rows are created for it, `changeDefault` refuses it,
  and registering one with a `defaultTaxCategory` is refused. Its rate applies to the whole transaction on the event date.
- `changeDefault` closes the open row on the day before the new `startDate` and inserts the new row. The new start must
  be after today, because taxes may already be written today, and after the latest date any row of the tax type
  occupies (its `endDate`, or its `startDate` while open), so periods never overlap and a written day is never re-taxed.
  The change takes an advisory lock on the org tax type, and a partial unique index allows one open row per org tax
  type, so two concurrent changes cannot leave two open defaults.
- A row references an `org_tax_type_category` row, not a bare category, through a composite FK on (category id, org tax type id), so
  the category row must belong to the row's own org tax type. The category must be in the tax type's supported set
  (`JurisdictionTaxTypeFetcher.getTaxType(...).supportedTaxCategories()`).
- Rows are created together with the org tax type through `createInitialRows`, called from
  `OrgJurisdictionTaxTypeService.createAll`. A line-item tax type must come with its first `defaultTaxCategory`, which must be
  in the supported set; a transaction-level one must not.
- `TaxCategoryResolver.resolve` picks the category on an event date for a batch of items: each item's own category from the
  `ItemTaxCategoryLookup` beans (asked in order, an item answered by one lookup is not asked of the next), else the org tax
  type's default row, else null (no tax). A product folder implements `ItemTaxCategoryLookup.findTaxCategories` for its own
  items, leaving out items with no category of its own; core references no product type. No class implements the
  lookup and nothing calls the resolver, so the seam is open for a product folder that classifies items.
- `OrgTaxTypeDefaultCategoryFetcher` is the read side: the default category of one or many org tax types on a date, in two queries
  however many are asked for, and the listed rows (`getAll`, and `toResponseDtos` for rows a write just touched). The `GET` endpoint, the category screen and the resolver
  read through it, so none depends on the service, which only writes.
- `OrgTaxTypeDefaultCategoryValidator.validateChangeAfterLock` holds every check of `changeDefault`, run with the lock held: the tax type level, the supported category, a start after today, a start after the latest date any row of the tax type occupies (its `endDate`, or its `startDate` while open), so a change can never overlap or be inserted before a scheduled one, and that the category has no day without a rate from the start date on (`OrgTaxTypeCategoryService.findFirstDayWithoutRate`): Standard and Reduced need a rate in force on the start date and rates that follow each other without a gap until one has no end date, so a default never runs without a rate. The refusal names the first day without a rate: when that is the start date it asks for a rate from that date, otherwise it names the date the rates run out and asks to extend them.
- The first default of a tax type (`createInitialRows`, the backfill) is not held to the offered rule, so a tax type can start on Standard before any rate exists. Each listed row then carries `rateIsMissing`: its category carries a rate and has a day without a rate from the row's first day in force (its start date while it is scheduled, today while it is current) onward, which the UI shows as "No rate configured". An ended row is never flagged.
- A tax type that is not active is read-only: `changeDefault` and `deleteFutureDefault` call
  `OrgJurisdictionTaxTypeActiveGuard.requireActive` before the lock, and the missing-rate flag in `toResponseDtos` is not
  computed for it. Activating the tax brings the flag back, so a default whose rates ran out while the tax was off shows
  as flagged again.
- `deleteFutureDefault` removes a row whose `startDate` is after today (status `FUTURE`), under the same advisory lock; any other
  status is refused. The row before it takes over the deleted row's `endDate`, so no gap opens and, when the deleted row was the open
  one, the earlier row becomes the open default again. The delete flushes before that update because the open-row unique index
  would otherwise see two open rows. The row is audited like any other (`_aud` records a delete revision). `DELETE
  secured/org-tax-type-default-categories/{id}` returns the row it re-extended (empty when none preceded it); the UI applies the returned row and removes the deleted id.
- `OrgTaxTypeDefaultCategoryReferenceCounter` counts current or future default rows per category row (kind DEFAULT).
- Ending the last rate of a category is refused while a default or an item override still points at it (`TaxRateCategoryCoverageValidator`), so a default never loses its rate silently.
- `OrgTaxTypeDefaultCategoryBackfillService.backfillMissingDefaults` is the admin data fix that first syncs the org's category rows with the definition's supported set, then gives existing org tax types a default row starting today. It skips transaction-level tax types.
- Endpoint: `secured/org-tax-type-default-categories`. `GET all` returns every row in the organization's schema; `POST`
  applies a change and returns the two rows it touched: the open default it closed (when there was one) and the new one. The UI patches them into its per-tax-type group by id and sorts by start date. Gated by `Module.TAXES` and organization admin.
  Rows come newest first, each with its `taxCategoryLabel` and a `status` (`FUTURE`, `CURRENT`, `ENDED`) worked out against the
  organization's today, so the UI sorts and derives
  nothing.
