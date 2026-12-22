# Easy Records — User-facing Wording

Applies to the server and the UI. Everything a user reads is covered: error and refusal messages, labels, column and
field names, descriptions, hints, info-icon text, button text, empty states and confirmations.

Our users run small businesses: a cashier, a shop owner, a stock clerk. Write for them, in the words they use at the
till, not the words we use in the code.

## Messages (errors and refusals)

- Tell a short story: what they tried, what stands in the way, what to do next. Three or four short sentences beat one
  long one.
- Use the real names and dates, in the form people say them ("10 March 2030", "Kenya - VAT"), never ISO dates or ids.
- Say how long is left ("in 5 days", "tomorrow") instead of leaving the user to count.
- Name the next step with the words on the screen: the menu, the tab or the button ("under Tax Rates").
- Say what is needed ("Choose a payable account"), not what they got wrong. No blame, no "invalid" or "illegal".
- Before a destructive action, say why it is offered and what happens afterwards.
- A message that reads like a log line or an exception is rewritten in the same change that touches it.

Build a refusal that names things (a tax, a category, a date) as `LibertyGenericException(messageParts)` with
`MessageParts` (`util`): one TEXT block per sentence, `MessagePart.bold` on the names the user acted on and
`MessagePart.boldDate` on dates (the server picks the display format through the date modifier, `MEDIUM_DATE` by
default, and the UI only displays it), and a LIST block when several items are missing. The heading is the first
argument of the first block, `MessageBlock.text("Heading", ...)`: short and plain, no names or dates, and the
exception message is derived from it. Blocks that belong together go in one `MessageGroup`; `MessageParts.ofBlocks` makes a single group. A refusal with nothing
to emphasise stays a plain message.

The response carries it as `messageParts`, beside `message`; in the UI it reaches the store as `errorMessageParts`.
A form that extends `BaseFormComponent` binds
`[failureMessageParts]="failureMessageParts()"` next to `[failureMessages]` on the element carrying `esrFormActions`,
and `<esr-form-feedback/>` renders it with `<esr-message-parts>`.

Worked example, a refused default tax category change:

> You can't make Reduced the default tax category for Kenya - VAT from 10 March 2030. Kenya - VAT has no Reduced rate
> yet. Add a Reduced rate under Tax Rates, then schedule the change again.

Not: "VAT has no Reduced tax rate yet. Add one under Tax Rates first, then change the default". It drops the date
and the jurisdiction, and "change the default" is not the action the user took.

More examples:

- Good: "This change took effect on 10 March, so it can no longer be deleted."
- Good: "On 3 March you scheduled Zero rated to become the default tax category from 10 March. Today is 5 March, so it
  takes effect in 5 days. If you delete this, Standard stays the default."
- Bad: "Only a default that has not started yet can be deleted" (talks in our terms: default, started).
- Bad: "Constraint violation on org_tax_type_default_category".

## Naming

- Reuse the words already on the screen for the same thing ("default tax category", not "the tax category products
  start with"). One thing has one name everywhere: menu, column, message, README.
- Pick verbs that match the button: "Delete" removes, and "cancel" reads as closing the panel.
- Name the thing the user acted on (the product, the tax, the supplier), not the field or the id.
- Keep software words out of anything the user reads: ids, enum names and codes, table, row, record, entity, payload,
  null, endpoint, cache, sync, timeline. Use the thing they know: product, sale, supplier, receipt, tax, price, stock.
- Show enums through their labels (`label` on the server, `prettifyEnum` or the label the server sends in the UI),
  never the raw value.

## Descriptions and info-icons

- A description says what the thing is for in the shop, and what changes when they use it. One or two short sentences.
- An info-icon answers the question a user would ask at that field ("What happens if I leave this empty?"). It never
  repeats the label.
- Say the consequence, with an example where a rule is hard to picture.
- Empty states say what is missing and the next step ("No tax rates yet. Add one to start charging this tax").

## Checklist before handing over

- Read each new string aloud as the cashier would. If it needs a developer to explain it, rewrite it.
- No ids, codes, ISO dates or enum names appear.
- Every refusal names the next step.
- The same thing carries the same name as elsewhere on screen.
