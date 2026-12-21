# Sale discounts

**Status:** Open.

## Quantity-scoped promotions
Medium priority. The discount model applies to a whole line. `buy 3 get 2 at 50%` needs discounts scoped to a subset of units on a line.

- Add a quantity scope to `SaleDiscountEntity`
- `effective_unit_price` on `sale_line` becomes a weighted average, or is dropped in favor of a stored `line_total`
- Affects note line pricing. Revisit once this is done.

## Manager override
Deferred. `approved_by` exists on `sale_discount` but authorization is not enforced. Add a role-based guard when the permission system is ready.
