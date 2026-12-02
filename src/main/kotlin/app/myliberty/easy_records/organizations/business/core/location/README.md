# Location Package

## Location types

A `LocationType` declares three module sets:

| Type    | `requires` (organization modules)  | `allowedModules` | `defaultModules` |
|---------|------------------------------------|------------------|------------------|
| `SHOP`  | `INVENTORY_MANAGEMENT`             | `SALES`          | `SALES`          |
| `STORE` | `INVENTORY_MANAGEMENT`             | none             | none             |

- `location_type` is required: `LocationValidator` rejects an insert without one, and the column is `NOT NULL`. It also
  rejects a type whose `requires` the organization does not hold, naming the missing modules.
- `LocationService.createLocation` writes a grant per `defaultModules` entry in the same call, through
  `ModuleGrantService.grantLocationDefaults`, which rejects a default outside the type's `allowedModules`.
  Activating an `allowedModules` entry later goes through the modules API (`platform/business/module`).
- `LocationResponseDto` and `OrganizationResponseDto` carry no modules. Clients read `secured/modules` and
  `secured/modules/locations/{locationId}`.
- A lookup that differs by purpose gets its own route, not a module check inside one route. The location product
  `search-for-sale` route carries a method-level `@RequiresModule(Module.SALES)` on top of the class's
  `INVENTORY_MANAGEMENT` gate and returns only priced products. `search-available` serves transfers and reports at any
  location that holds `INVENTORY_MANAGEMENT`, with no price filter.

To give a type a new ability, add the module (location scope), list it in the type's `allowedModules`, and gate the
endpoints with `@RequiresModule`. `ModuleDefinitionValidator` fails startup when the sets contradict each other.
