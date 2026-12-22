# Tax rate

A dated rate of an organization tax type (`orgJurisdictionTaxTypeId`, required).

- `orgTaxTypeCategoryId` is null if and only if the org tax type applies at the transaction level; `TaxRateService`
  enforces both directions on create. A line-item rate names a `taxCategory` (Standard when omitted) that carries a rate
  (`TaxCategory.carriesRate`) and resolves to that org tax type's open category row, so the category row always belongs to the
  rate's org tax type. A transaction-level rate that names a category is refused. The category is fixed once the rate is saved.
- `TaxRateService` create and update take the same advisory lock as a default-category change, keyed by the org tax type,
  so ending a rate and changing the default never interleave. An update takes the lock before it reads the rate, so it
  never writes back a copy that a lock holder ahead of it has already changed.
- A tax type that is not active is read-only: create and update call `OrgJurisdictionTaxTypeActiveGuard.requireActive`
  before the lock (an update first checks that it changes something and that the rate exists), so an inactive tax
  refuses every change to its rates ahead of any rate rule. Those rules run again once the tax is activated.
- `TaxRateCategoryCoverageValidator` refuses ending a category's last rate while a default or an item override still
  uses the category; the refusal's payload lists what uses it.
- `TaxRateFetcher` (`api/`) answers the reads other domains and the endpoint need: the rate list, the rates in force on
  a date, and the categories with or without a rate. `TaxRateService` only writes.
- `TaxRateLookup` answers the reads the rules need (by id, the rates of one org tax type, a rate in force for a
  category). `loadRatesOf` reads the rows of one org tax type once, inside the caller's transaction, as a `TaxTypeRates`
  that the open-rate, overlap and same-name rules all query, so a create or update reads them once. It does not use the
  cached list: the cache is evicted
  before the commit, so a rule checked against it could approve a change the lock holder ahead of it has already made
  impossible.
- Overlap: `TaxRateOverlapValidator` owns every date overlap and take-over rule. A rate may not overlap another rate
  of the same org tax type and category, whatever the names. A transaction-level org tax type has one category-less
  rate in force at a time.
- Name: a rate's name is unique among the rates with no end date of one org tax type, whatever their category and
  letter case. It is checked on create, on rename, and when clearing an end date reopens a rate. A rate that takes
  over from an open rate may reuse its name. An end date that is resubmitted unchanged is not validated again, so an
  expired rate can be renamed. Names are stored trimmed with inner spaces collapsed (`StringUtils.normalize`).
- Take-over: a new rate that starts after the open-ended rate of the same org tax type and category (the rate with no
  end date) ends that rate the day before it starts, in the same transaction, so a rate change is one action with no gap.
  A new rate that has an end date is a temporary rate: the replaced rate's terms resume the day after it ends, as a new
  open-ended rate with the same name (`TaxRateCache.createOpenEndedCopy`), so the category stays covered.
  The new start must be after today, since the closed rate's end date would otherwise rewrite days already in force.
  Any other rate in the new rate's range still refuses as an overlap. `TaxRateService.create` finds the rate once
  (`TaxTypeRates.findOpenRate`), hands it to the validators and closes it. `TaxRateCache.save` flushes so the closing
  update reaches the database before the new insert, because Hibernate runs inserts first and the open-name unique
  index would reject them.
- An update may clear a rate's end date to reopen it. The cleared rate is checked for overlap like any other end date change.
- `findActiveTransactionRateForDate` returns the whole-transaction rate by org tax type; it never returns a rate that has a
  category. Sales read only this lookup: a line-item rate is recorded and shown but not applied to a sale. `SaleTaxFinalizer`
  keeps only org tax types that are ACTIVE when it runs, whatever the sale's date. `findActiveRatesByOrgTaxTypeCategoryId` returns the rate in force per category row.
- `findFirstUncoveredDates` answers, for pairs of a category and a date, which have a gap and where the first
  uncovered day is. A pair is covered when a rate is in force on the date and the rates follow each other without a day
  between them until one has no end date (`TaxRateCoverage`, which answers with a `TaxRateCoverageResult`: covered without end, or a gap starting on a date). A default has no end date, so it needs exactly that. The
  default category screen flags a default whose pair has a gap.
- A rate only keeps its category covered if it is in force the day after the one being ended: a rate that starts later
  leaves a gap. Transaction-level rates have nothing pointing at them. `TaxRateReferenceCounter` reports
  the rates under a category (kind `RATE`) so a category cannot be closed while a current or future rate uses it.
- A rate carries two billing flags, `taxIsBilledToCustomerSeparately` and `taxIsIncludedInTaxableAmount`; a rate with both true is refused.
