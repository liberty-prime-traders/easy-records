# module

What an organization or one of its locations holds. The server resolves it and clients test the result, so clients carry
no composition rules.

## Model

- `Module` (`cross_tier/core/module`): `scope` (`ORGANIZATION` or `LOCATION`), `requires` and `removal`. An entry may
  only require entries declared above it. Organization modules are `ACCOUNTING`, `TAXES`, `LOANS`,
  `INVENTORY_MANAGEMENT`, `RENTAL_MANAGEMENT` and `BARCODE_SCANNING` (requires `INVENTORY_MANAGEMENT`); `SALES` is the
  location module. Every requirement is an organization
  module, held by the organization.
- `RemovalPolicy`: `FREE` is blocked only by dependents, `GUARDED` also needs the owning domain's
  `ModuleLifecycle.checkRemovable()` to pass, `LOCKED` is never deactivated (`ACCOUNTING`).
- `SignupTemplate`: the modules an organization starts with (`RETAIL_SHOP`, `RENTAL_PROPERTY`). Without one the
  organization starts with `ACCOUNTING` only. The template is recorded in `organization_signup_template` and nothing
  reads it afterwards.
- `module_grant` (platform schema, `MODGR`): one row per grant period. `location_id` is null for an organization
  module. Deactivation stamps `revoked_at`/`revoked_by`; rows are never deleted. A partial unique index allows one
  active row per organization, location and module.

## Reading and writing

- `ModuleResolver` is read-only and caches active grants per organization (Caffeine). It is evicted after commit by
  `ModuleGrantService` and on `TenantCachesClearedEvent`. An organization holding a module without its requirements is
  logged at WARN, not rejected.
- `ModuleGrantService` is the only writer. Activation needs every `requires` held and runs the module's
  `ModuleLifecycle.onActivate()` in the same transaction. Deactivation checks, in order: `LOCKED`, active dependents
  (including location modules of the organization), then `GUARDED` removal. Nothing cascades.
- Lifecycles: `AccountingModuleLifecycle` (seeds accounts and accounting configuration), `TaxesModuleLifecycle`
  (blocks removal while a tax type is active), `LoansModuleLifecycle` (blocks removal while a loan is open).
- `ModuleDefinitionValidator` fails startup when modules, templates and location types contradict each other.

## Gating

- Every controller under `organizations/rest/endpoints` and `locations/rest/endpoints` carries exactly one class-level
  `@RequiresModule(...)` or `@CoreEndpoint`; `ArchitectureTest` enforces it. `allOf` lists modules that must all be held and `anyOf` lists modules of which at least one must be, so
  `@RequiresModule(Module.ACCOUNTING, anyOf = [Module.TAXES, Module.LOANS])` means accounting plus either. A method-level `@RequiresModule` adds to the class gate and never loosens it.
- `ModuleGateInterceptor` answers 403 with `{"code": "MODULE_NOT_GRANTED", "missing": [...]}`. Platform endpoints sit
  outside the gate.
- Barcode scanning (`BARCODE_SCANNING`) gates routes by annotation: `ProductBarcodeEndpoint` at class level, and
  `ProductEndpoint.with-barcodes` and `LocationProductEndpoint.scan-for-purchase` at method level. Two workarounds
  carry barcodes in a body or query parameter of a route whose other use needs no module, so they check at the point
  where barcodes are consumed with `ModuleGuard.requireGranted`: the product search `barcodeValues` filter in
  `ProductBarcodeDataFetcher.findOwnersOfSearchedBarcodes`, and sale line scans in `SaleSessionBarcodeLineFolder.fold`.
  The guard throws the same `ModuleNotGrantedException` the interceptor does, so both answer the same 403.
- Shared code checks `ModuleResolver` before module-specific work: `SaleTaxFinalizer` only computes tax when `TAXES` is
  held, and the payments report leaves out a source whose module is not held.

## API (`organizations/rest/endpoints/core/ModuleEndpoint`, `secured/modules`)

- `GET` lists organization modules; `GET locations/{locationId}` lists location modules plus the organization's active
  modules. Each module carries `status`, `canActivate`, `canDeactivate`, `blockedReason`, `requires`, `requiredBy` and
  `history`, all computed by the server. These two feed the module screens only.
- `GET held` is what access checks read: `{"organization": {"ACCOUNTING": true, ...}, "locations": {"<id>": {"SALES":
  true}}}`, built from the cached grants with no history or user lookups. Every location of the organization is listed
  with every location module.
- `GET {module}/deactivation-check` (and `locations/{locationId}/{module}/deactivation-check`) runs the deactivation checks without writing.
- `POST {module}/activate` and `POST {module}/deactivate` (`locations/{locationId}/{module}/...` for a location module) are organization admin
  only. Rule violations answer 409. A successful change returns the refreshed state (the organization list, or the
  location's modules). `ModuleManagementService` writes through `ModuleGrantService`, then reads through
  `ModuleStateFetcher` after the grant transaction commits, so the flags never reflect a stale cache. The
  fetcher builds every status response and runs in no transaction of its own.
