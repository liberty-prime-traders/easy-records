# Org tax type default category

The dated default `TaxCategory` for each organization tax type. Rows form a timeline per `orgJurisdictionTaxTypeId`:
exactly one row has a null `endDate` (the current default), and earlier rows are closed.

For tax types that do not classify supplies the VAT way, the category only selects which dated rate applies, or none. Do not
present the values as legal categories.

- A tax type that applies at the transaction level has no default: no rows are created for it, `changeDefault` refuses it,
  and registering one with a `defaultTaxCategory` is refused. Its rate applies to the whole transaction on the event date.
- `changeDefault` closes the open row on the day before the new `startDate` and inserts the new row. The new start must
  be after the open row's start and after the latest closed `endDate`, so periods never overlap.
- A row references an `org_tax_type_category` row, not a bare category. The referenced category must be offered
  (`OrgTaxTypeCategoryService.offeredTaxCategories`): ZERO_RATED and EXEMPT always, STANDARD and REDUCED only while the org tax
  type has a current or future rate of that category. The check runs when the default is changed, not when rates change.
  The very first default is exempt from it, because no rate can exist before the tax type does.
- Rows are created together with the org tax type through `createInitialRows`, called from
  `OrgJurisdictionTaxTypeService.createAll`. The first category is the one the Add Tax Type screen sends; without one it is
  STANDARD when supported, else the only supported category when exactly one, else the request is refused
  (`resolveInitialTaxCategory`).
- `TaxCategoryResolver.resolve` picks the category on an event date for a batch of items: each item's own category from the
  `ItemTaxCategoryLookup` beans (asked in order, an item answered by one lookup is not asked of the next), else the org tax
  type's default row, else null (no tax). Each product folder implements `ItemTaxCategoryLookup.findTaxCategories` for its own
  items, leaving out items with no category of its own; core references no product type. Nothing consumes the resolver yet.
- `OrgTaxTypeDefaultCategoryReferenceCounter` counts current or future default rows per category row (kind DEFAULT). It
  feeds the platform's removal refusal and the refusal to end the last STANDARD/REDUCED rate.
- `backfillMissingDefaults` is the short-lived admin data fix that first syncs the org's category rows with the platform's supported set, then gives existing org tax types a default row. It skips transaction-level tax types.
- Endpoint: `secured/org-tax-type-default-categories`. `GET all` returns every row for the organization's tax types; `POST`
  applies a change and returns that tax type's full history. Gated by `Module.TAXES` and organization admin.
  Rows come newest first, each with its `taxCategoryLabel` and a `status` (`FUTURE`, `CURRENT`, `ENDED`) worked out against the
  organization's today, plus `rateIsMissing` (its category carries rates and has no current one), so the UI sorts and derives
  nothing.
