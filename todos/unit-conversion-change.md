# Changing a unit's conversion after records exist

**Status:** Open. Raised while planning unit and storage tests for purchase, delivery, sale and revision
(see `purchase-to-revision-tests/units-and-storage.md`).

---

## Why this exists

A user-defined unit's size (`unitsOfBasePerUnit`) and base unit can be edited with no check against purchase lines,
stock, sales or deliveries that use it. Two business events look the same to the code but need different recoveries:

- **A mistake:** the crate was always 10 bottles and someone entered 12. Stored quantities are wrong, money is right.
- **A real change:** the supplier moved from 12 to 10 from some date. History is right, new records use the new ratio.

Records snapshot the factor (`storageUnitsPerUserProvidedUnit`), stock movements also snapshot their quantity and
breakdown texts. Everything else renders from the current graph: purchase, delivery and sale line responses, the
location product `stockBalanceBreakdown`. After an edit a purchase line shows `quantityNetOrdered` from its snapshot next
to a `quantityNetOrderedBreakdown` from the new graph, and a delivery against an existing order takes its factor from the
current graph, not the order's snapshot.

## Proposed direction

1. **Real change: add a unit, do not edit.** "Crate (10)" beside "Crate". Needs a `retired` flag so the old unit stops
   being selectable for new documents.
2. **Mistake: correct through delivery-line revisions.** Re-entering the same typed quantity under the corrected ratio
   replaces the stock layer, restates cost per storage unit and the cost of goods sold of what was sold, with a zero ledger
   delta when the total paid is unchanged. Needs an impact preview for a ratio edit (lines and layers using the unit and
   what a revision of each would change). Verify in the phase 4 revision tests that an unchanged total posts nothing.
3. **Display rule.** Documents show the entered unit plus the root unit from the snapshot ("2 Crates (24 Bottles)"),
   history shows stored text, current balances show the live multi-level breakdown.

## Decisions needed

- Retire flag: yes or no, and does it block new documents only.
- Is editing the size of a used unit allowed, refused, or allowed only as a flagged correction.
- Delivery against an existing order: take the order line's snapshot factor when the unit is the same.

## Tests to write once decided

- Document unchanged after its unit is edited (fails today).
- Stock history keeps its text and factor after an edit (should pass today).
- Delete and edit of a used unit: refused with a message, or a foreign key failure (finding).
- Phase 4: revise a delivery line after a corrected ratio, zero ledger delta, cost per bottle restated.

## Finding scenarios to explore (delivery after an edit, not yet written as features)

A delivery takes its factor from the current unit graph, while the order line keeps its own snapshot. The over-delivery
check compares typed quantity times the delivery's factor against the line's pending storage units (stored ordered
minus delivered). Total bottles can never exceed the order, but the unit the buyer types in no longer matches. Both
cases below use a group "Beverages" (base "Bottle" coded `btl`, "Crate" coded `crate` = 12 bottles), a product "Cola"
with base unit `crate`, and an order of 2 crates at 120.00 each (stored factor 12, 24 bottles). Intended home:
`delivery_unit_edit.feature`, tagged or titled as findings. Each documents today's behavior and must not be asserted as
the intended result until the decision above is made. Neither is run yet; expected values are traced, not observed.

1. **Crate edited down to 10, then 2 crates delivered.** Expected today: accepted (20 bottles against 24 pending).
   Check: line `storageQuantityDelivered` 20 and still 4 bottles pending, purchase status `PARTIALLY_DELIVERED`, stock
   entry `storageBatchSize` 20, delivered total 240.00, ledger 240.00. Question: should "2 crates" be able to leave a
   clerk unable to close an order they ordered and received in full, with the ceiling still moving to the delivered
   total only once it completes?
2. **Crate edited up to 14, then 2 crates delivered.** Expected today: rejected (28 bottles against 24 pending), with a
   message that renders the pending quantity in the new unit (about 1 crate 10 bottles). Check: status 400, message,
   nothing written (no delivery, entry, movement or ledger group), line unchanged. Question: should a correct receipt
   of what was ordered ever be refused because a unit was corrected afterwards?

Related checks worth adding with them:
- The same two cases in the opposite order (edit after a partial delivery), where the first delivery keeps its own
  factor and the second uses the new one.
- Cancel after an edit: `guardCancelQuantity` also compares in storage units, so canceling "1 crate" after an edit
  takes the new size too. Same shape, same question.
- Payment ceiling after case 1: the ceiling follows the delivered total once every line's pending is zero, so with 4
  bottles stuck pending the ceiling stays at `max(poTotal, deliveredTotal)` and never locks.

## Scenarios already written that document today's behavior (revisit with the decision)

All are unrun when listed here. Each asserts only stored facts or messages traced from the code; the items marked
"untraced" are rendering assumptions that a run may contradict and that must be settled before the decision.

| Feature | Scenario | What it fixes in place today | Untraced |
|---|---|---|---|
| `purchase/purchase_units.feature` | A unit edited between two orders gives each order line the size it was ordered with | Two lines on one product, factors 12 and 10, unit costs 120 and 100 | Second order's breakdown "2 Crates" for 20 bottles with the crate as base unit |
| `delivery/delivery_unit_edit.feature` | A delivery after the edit takes the new size and the order line keeps the size it was ordered with | Line factor stays 12, delivered counter 10 bottles, stock entry 10 bottles at 120.00, movement factor 10, ledger 120.00 | On-hand reads "1" crate |
| `delivery/delivery_unit_edit.feature` | An edit between two deliveries leaves layers of different sizes and the books equal to the money paid | Layers of 12 and 10 bottles, Inventory and Trade Payables 240.00 | On-hand "2.2" crates |
| `delivery/delivery_unit_edit.feature` | Stock history keeps each movement's own text and says where a unit's size has since changed | Movement factors 12 and 10, drift note "1 Crate was 12 Bottles" on the older movement only | Texts "1 Crate", "2 Crates 2 Bottles"; depends on how a custom chain renders when the base unit is the crate |

When the decision lands:
- If a delivery takes the order line's snapshot factor, the delivery scenarios above change (entry size 12, not 10) and
  the two findings in the previous section turn from findings into expected behavior.
- If a display rule is chosen ("2 Crates (24 Bottles)"), the order-after-edit scenario gains the response text it
  currently leaves out on purpose.
- Settle the untraced rendering first: run the four scenarios, read the actual texts, and correct the expectations
  before treating them as the baseline.
