# Tax type

- `supportedTaxCategories` is empty exactly when `taxApplicationLevel` is `TRANSACTION`: a tax that applies once to the whole
  transaction has no items to tell apart. Every other level keeps at least one category. `TaxTypeService` enforces both
  directions on create and update; moving to the transaction level without sending a set empties it, and moving off it needs
  a set in the same request. `TaxCategorySetConverter` reads an empty column as an empty set, not null.
- The application level cannot change once any organization has an org tax type on it (`TaxApplicationLevelLock` visits every
  organization). Supported categories can still change by the rules in `TaxCategorySetPropagator`.
