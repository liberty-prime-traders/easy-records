# org_default_price_basis

A dated org setting: do the prices the org enters include tax? One open row per module and direction (`SALES` /
`OUTPUT` "prices you charge", `INVENTORY_MANAGEMENT` / `INPUT` "prices you pay"). The pairs come from `TaxTrigger`:
every trigger's `owningModule` and `direction`.

- `OrgDefaultPriceBasisService.change` ends the open row the day before the new start date and adds the new row. A start date
  on or before an existing row is refused, as is a module the org does not hold or a direction the module has no
  triggers for.
- Granting a module seeds an open `INCLUDES_TAX` row starting on the grant date, through `SalesDefaultPriceBasisLifecycle` and
  `InventoryDefaultPriceBasisLifecycle` (`ModuleLifecycle.onActivate`). If a row for the pair exists, nothing is created. The
  brief asks for org or business type defaults first; no such concept exists in the repo yet.
- `OrgDefaultPriceBasisFetcher.resolve` reads the row covering the event date and falls back to `INCLUDES_TAX` when none does.
- The page lists only cards for modules the org holds. Turning a module off hides its card; the rows stay.
