# Design: making cost restatements auditable

Status: design only, nothing built. Worked example: Nov 15, 2026, location loc-1.

## 1. The problem, in auditor terms

On Nov 15 the dashboard says COGS 1,136.96 and Product Health says 2,760.00. Both are right:

| | Figure | What it is |
|---|---|---|
| Cost of the sales made on Nov 15 | 2,760.00 | `SL` postings = active `sale_line_cogs` of Nov 15 sales |
| Cost corrections recognised on Nov 15 | −1,623.04 | `SCR` postings from STRV14 (−99.60), STRV15 (−60.00), STRV16 (−1,463.44) |
| Dashboard COGS | 1,136.96 | sum of both |

What the auditor needs and today cannot get from any screen:

1. **Today's profit is flattered.** Net profit 2,034.58 (63.2% margin) includes a 1,623.04 gain from correcting older sales.
   Without it, gross profit on today's sales is 459.84 (14.3%). Nothing on the dashboard says so.
2. **Where was cost overstated?** Which sales, on which days, by how much. The overstatement sat on the Nov 2 delivery
   layers (PCHDL18, PCHDL19) and on every sale that drew from them before Nov 15.
3. **Earlier days changed after the fact.** Product Health for Nov 2–14 now shows the restated (lower) cost, so it no
   longer matches a printout taken before Nov 15, nor the dashboard for those days (the ledger kept the original cost
   on the sale day and booked the correction on Nov 15). Nothing marks those rows.
4. **What caused it and who did it.** Revision reason ("Price from 141.6 to 140"), delivery line, old and new
   quantity and unit cost, user, time.

Which corrections matter is decided by sale date against the range being viewed (3.3.1), not by posting type. In this
example all restated sale lines should have `date_sold` before Nov 15 (verify with the `RPL` query); a revision that
touches a sale inside the range nets out and is not flagged.

## 2. What exists today (anchored)

| Fact | Where |
|---|---|
| Each revision writes tagged movements: `REVERSED_BY_REVISION` carries the old cost, the replayed draws carry the new, all with `stock_revision_reference`; `document_reference` / `detail_reference` name the sale and sale line | `stock_movement.yml` (`stock_revision_reference`, `moved_cost`), stock_revision README "The walk-through" |
| The per-consumer old/new cost is already rebuilt from those movements for a reissue | stock_revision README, Ledger section ("A reissue rebuilds both restatement events from the movements tagged with the revision") |
| `sale_line_cogs` chains ACT/RPL rows per line but does **not** say which revision produced a row | `SaleLineCogsEntity` (`sale_line_id`, `cogs_total`, `status` only) |
| The ledger keeps one net `SCR` group per revision, no per-sale detail | `SaleCostRestatedEvent` (totals only), `SaleCogsRestatementAccountingProcessor` |
| The preview already tells the per-sale story (old → new cost, why, net profit change, ledger entries) but only **before** save; nothing shows it after | `DeliveryLineRevisionPreviewer`, `RevisionPreviewStoryWriter`, `RevisionLedgerPreviewWriter`; UI `revision-preview-dialog` |
| Delivery subgrid shows a revised line as struck through with a "Revised" tag, nothing more | UI `delivery-subgrid.component.html:25-31` |
| The sale screens show no cost at all | UI: cost appears only in product-sales-report and performance-tab |
| Dashboard COGS is one figure: `COST_OF_GOODS_SOLD − FREE_GOODS_RECEIVED` over all P&L sources | `DailyPerformanceService.kt:69` |

So the data to answer every question already exists in the movements. What is missing is one reader over it and the
places that show it.

## 3. Design

### 3.1 One source: the restatement record (backend)

A read-only `StockRevisionRecordFetcher` in `stock_revision/api`, built from the tagged movements with the same
derivation the reissue uses (so the record, the event and the ledger cannot disagree, as with `RevisionLedgerEntries`).
Per revision:

- **Header:** reference, revised at, by, reason, delivery reference and delivered at, revised line → replacement line,
  old and new quantity, unit cost and line total.
- **Consumers:** per sale line, sale reference, `date_sold`, product, quantity it held on the layer, old cost,
  new cost, change. Stock adjustments the same, with their category. Transfers if any. Plus one row for the stock
  still in the layer when the revision was made (old and new value), so the header change reconciles
  (1,600.00 = 1,463.44 + 136.56). It is frozen at revision time; later sales from the layer never alter the record.
  To verify: derive it as line quantity minus consumers at the revision, and confirm the tagged movements carry it.
- **Postings:** each ledger group the revision caused (`PDR`, `SCR`, `SAR`) with its posting date and amount.
- **Totals:** change per consumer type, matching the `SCR` / `SAR` amounts.

Every screen below reads this record or a filtered list of it. Text comes from a writer, as with the preview
(the screen only places it).

### 3.2 Schema: no change

No `stock_revision_id` on `sale_line_cogs`. Product Health only needs a line's confirm-time cost (its earliest
`sale_line_cogs` row) and its current cost (the `ACT` row); both are there. Which revision caused a change comes
from the record in 3.1 (movements carry `stock_revision_reference` and the sale line in `detail_reference`).
Revisit only if a screen needs a line's step-by-step cost chain without the movements.

### 3.3 Dashboard Performance (the snapshot): split, don't move

Keep the headline COGS as the ledger figure, because it ties to the books and to closed periods. Split it into its parts:

```
Cost of goods sold                KES 1,136.96
  Cost of sales in this period      2,760.00
  Cost corrections to earlier sales −1,623.04   (3 delivery revisions) ›
Gross profit                      KES 2,082.88   64.7% margin
  on this period's sales alone        459.84   14.3% margin
```

- Backend: `DailyPerformanceResponse` gets `costOfSales` and `costCorrections` per day and in `totals`.
  `costCorrections` is the change in cost on sales dated before the range, taken from the 3.1 record, not read off the
  posting type. `costOfSales` is everything else, so a revision or void that touches a sale inside the range is just part
  of that range's cost of sales. They still sum to the ledger figure; `costOfGoodsSold` stays their sum minus free goods. Free goods is shown as its own line when non-zero
  (it is the other COGS component Product Health never sees).
- Voids of earlier sales are in the split (3.3.1 applies unchanged): `voidedEarlierSalesNet` (net sales effect, negative)
  and `voidedEarlierSalesCost` (cost reversed) show as "Voids of earlier sales" under Net sales and "Cost reversed by
  voids of earlier sales" under Cost of goods sold. A void of a sale inside the range nets out of both and is not
  flagged. Net profit gets a "without the void" sub-line the same way as for corrections. Both amounts come from the `SLV`
  posting (event amounts, and the sale's active cost rows at void time), not from `sale_void`, which holds no amounts.
- The correction line opens a list of the revisions in the range (from 3.1): reference, delivery, reason, amount,
  and per revision the sales it corrected with their sale dates. That answers "where was it overstated" from the
  snapshot itself.
- A tile note when prior-dated corrections exist: "Includes cost corrections to sales made before this period."
- Rejected: attributing the correction back to the sale day on the dashboard. The ledger books it in the current
  period on purpose (earlier periods may be closed), and the dashboard must tie to the ledger.

### 3.3.1 Which corrections count

A correction is relevant to a range when it changes the cost of a sale dated outside that range. The test is the sale's
`date_sold` against the range, from the 3.1 record. Posting type, amount and net effect do not decide it.

| Posted | Sale dated | Dashboard treatment |
|---|---|---|
| In the range | In the range | Part of cost of sales. Nets out, not flagged (a revision or void of a sale inside the range, on any day of it, including a void and re-ring) |
| In the range | Before the range | "Cost corrections to earlier sales", flagged (the 3.3 split) |
| After the range | In the range | The range is stale against today. Note: "Cost of sales in this period was corrected after it ended: −1,623.04 (3 revisions, posted Nov 15). Product Health shows the corrected cost." The headline stays as booked; gross and net profit "after later corrections" show as sub-lines |
| After the range | After the range | Not relevant to this range |
| In the range | After the range | Cannot happen, a correction is posted on or after the sale date. Guard against backdated postings, no screen |

- A void posted after the range ended, to a sale inside it, gets the same "after the range" note, covering net sales and
  cost: "A sale in this period was voided after it ended".
- One revision can touch sales on both sides of the boundary. Split it per sale. The revision list counts only the
  relevant portion; its delivery record (3.4) still lists every sale it touched.
- The correction line shows whenever any prior-dated correction exists, even if they net to 0.00, and the list shows the
  gross movement. Hiding a net-zero line would hide activity.
- The "after the range" note comes from the same record: consumers with `date_sold` in the range and a revision posted
  after the range end. Ledger periods are never restated.
- Totals compare against the range start. Trend chart days compare against their own day (open question 4).
- The boundary is the viewed range, not the fiscal period (open question 3).

### 3.4 Delivery screen (the cause): the preview, frozen

On a revised line (and its replacement), a "Revision STRV16" link opens the saved record: the same layout as the
preview dialog (change summary, affected sales and adjustments with old → new cost, ledger entries), now marked
as posted, with who, when and the posting date. The auditor starts from the delivery and sees every sale it touched.
Reuse `revision-preview-dialog`'s layout; the content is the record from 3.1, not a new preview.
The Severity column (Blocks save / Warning / Note) describes how a row affects saving, so it has no meaning on a posted
record. Replace it with a Type column using the consumer types from 3.1 (Sale, Stock on hand, Stock adjustment,
Transfer). The record shows what the revision did, not the batch's state today: the stock-on-hand row is the
revaluation of what was left in the layer at the moment of revision, and says it has no profit effect. Severity stays on the live preview only.

### 3.5 Product Health (the effect on sales): mark what moved

The sale screen shows no cost, so Product Health is where cost per sale is seen. It reads active cost rows, so a day's
figures change when an older delivery is revised. Mark it:

- Row tag "Cost corrected" when any line in range has a restated cost, with the net change.
- The product's lines grid (per sale line, on the product detail page's Sale lines tab) shows cost at confirm and the
  revision(s) that moved it as a second line inside the existing Purchase Cost cell ("original COGs 56,640.00", with the revision number, STRV16, on its own line to save width), linking
  to the delivery record (3.4). No column is added. The cell becomes three lines; check it against the grid's 55px row height.
- Layout, from the current screens: the list has 8 columns and a fixed 55px row height, so the tag goes beside the
  product name (where "Sold below cost" and "High margin" sit) and the amounts go in a second line inside the COGs, Net
  sales and Qty sold cells. A product with both a correction and a void gets one combined "Restated" tag.
- Range footnote: "Costs include corrections made after the sale. The dashboard shows them on the day of the
  correction."

Day buckets carry one more additive total, the cost change since confirm (current minus earliest row), which fits
the bucket rule (additive only). The revision names come from 3.1, on the lines grid only.

Voids (amounts only, no voided lines). The report reads `CONFIRMED` sales only, so a voided sale leaves its sale day and
there is no line left to mark. Voided lines are not pulled back into the result; the amounts explain the gap.

- Product row: a "Sale voided" tag next to "Cost corrected", with what was removed (sales count, net sales, cost),
  linking to the void.
- Mark a sale only when its sale date is in the range and the void was posted after the range ended (3.3.1). A void
  inside the range leaves both screens agreeing. A void of a sale before the range is a dashboard-only item.
- Amounts come from the `SLV` posting for the sale: net sales from the void event amounts, cost from the sale's active
  `sale_line_cogs` total at void time. `sale_void` holds no amounts.
- Range footnote states the difference, as for corrections.
- Reconciliation line: dashboard cost as booked, less corrections and voids posted after the range to sales inside it,
  plus corrections and voids posted in the range to earlier sales, equals Product Health cost. It uses the four classes
  of 3.3.1, so no lines are needed.
- Day buckets are cached for 15 minutes and not evicted on confirm or void. The tag, footnote and reconciliation must come
  from the same data as the totals, and the voided figures must be additive per day like the other bucket totals.

## 4. The same class, beyond cost corrections

A void of an earlier sale does the same thing: the dashboard lowers the void day (`SLV`), Product Health lowers the
sale day (it drops the sale). Net sales disagree too, not only COGS. Decided: the 3.3 split names voids the same way
("Voids of earlier sales"), using the void's sale date. The 3.3.1 rule applies unchanged: a void of a sale inside the
range nets out and is not flagged; a void of an earlier sale is. A void also reverses revenue, so its line carries the
net sales effect as well as the cost effect, unlike a cost correction. On Product Health a voided sale drops out of its
sale day; 3.5 covers how its row is marked. Stock-adjustment restatements (`SAR`) move internal use and
shrinkage, not COGS; they already show in expense lines and only need the 3.1 record's link.

## 5. Order of work

1. 3.1 record (everything else depends on it).
2. 3.3 dashboard split (fixes the misleading margin, smallest UI).
3. 3.4 delivery record (reuses the preview dialog).
4. 3.5 Product Health marks.

Permissions are out of scope for now.

## 6. Open questions

1. Resolved: voids of earlier sales are in the dashboard split now (3.3, 4).
2. Resolved: the Gross profit tile leads with the margin on all costs booked in the period (64.7%, ties to the
   ledger), with this period's sales only (14.3%) as the sub-line.
3. Is the boundary the viewed range (recommended) or the fiscal period? The fiscal period suits closed-period reporting
   and could be added later.
4. Trend chart bars: compare each bar's own day (proposed) or the whole range?
5. Resolved: Product Health marks voided sales at product level with amounts only, no voided lines (3.5).
6. Consolidation. `SaleUpdater.voidSourcesOfConsolidation` voids the source sales (reason "Consolidated into <reference>",
   the same void path and `SLV` postings) and a consolidated sale is created. By the 3.3.1 rule, earlier-dated sources
   would show as "Voids of earlier sales" while the consolidated sale counts as this period's sale, which overstates
   "this period's sales alone". Not verified: the consolidated sale's `date_sold` and whether stock is re-drawn at a
   different cost. Decide whether consolidation voids are excluded or netted against the consolidated sale. The reason
   text is the only marker today, which is too fragile to key on.
7. Product Health list and lines grid: gross profit and margin share one column in the mockup. Each has its own sort
   today, so the merged header needs both sort options.
