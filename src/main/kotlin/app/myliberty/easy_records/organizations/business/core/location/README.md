# Location Package

## What an organization runs and a location can do

Access is decided at two levels and never by checking a type at a call site.

| Level      | Type                      | Meaning                                                               |
|------------|---------------------------|-----------------------------------------------------------------------|
| Business   | `OrganizationBusinessType`| What the organization runs (`RETAIL`, `RENTAL`); one per organization |
| Capability | `LocationCapability`      | A single ability of a location inside that business (`SELLING`)      |

A `LocationType` belongs to exactly one business type and lists the capabilities it has.

| Type    | Business | Capabilities |
|---------|----------|--------------|
| `SHOP`  | `RETAIL` | `SELLING`    |
| `STORE` | `RETAIL` | none         |

- `location_type` is required: `LocationValidator` rejects an insert without one, and the column is `NOT NULL`. It also
  rejects a type whose business differs from the organization's, so an organization never mixes businesses.
- `SessionContextProvider.initOrganization` puts the business type on `OrgSession` (an organization without one is
  refused with "This organization has no business type"); `initLocation` puts the capabilities on `LocationSession`.
  `organizationRuns(businessType)` and `locationSupports(capability)` read them and throw `TenantMissingHeaderException`
  when the request lacks the matching header.
- `LocationResponseDto.modules` is the resolved set clients test: the location's business (`RETAIL`) plus its
  capabilities (`SELLING`), and nothing when the organization does not run the location type's business
  (`LocationType.modulesIn`). Composition lives here, so a client checks one module and never combines a
  business with a capability. `OrganizationResponseDto.modules` is the organization's business, so screens with no
  location test the same modules.
- `EndpointAccessInterceptor` answers 400 before the handler runs. **The business gate needs no annotation:** an
  endpoint under `locations.rest.endpoints.<product>` or `organizations.rest.endpoints.<product>` requires the
  organization to run that business (each `OrganizationBusinessType` lists its `endpointPackages`; `core` is open to every
  organization). An endpoints package that is neither core nor listed fails the request loudly instead of serving it
  ungated. A capability is declared with `@RequiresLocationCapability` on the class or the method (the
  method wins).
- A lookup that differs by purpose gets its own route, not a capability check inside one route. The location product
  `search-for-sale` route carries `@RequiresLocationCapability(SELLING)` and returns only priced products.
  `search-available` serves transfers and reports at any location of a retail organization, with no price filter.

To add a business, add an `OrganizationBusinessType` with its endpoint packages and the location types that belong to it.
To give a type a new ability, add the capability with its `Module`, list it on the types that have it,
and annotate the endpoints; `ArchitectureTest` keeps `@RequiresLocationCapability` inside business endpoint packages.
