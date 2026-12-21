# Easy Records — Coding Conventions

Apply these rules to every file touched in this session.

## Naming

- Variable and param names are **verbose** — never abbreviate. `purchasePaymentCeilingService`, not `ceilingService`.
- **Param name must match its type**: `saleSaveRequest: SaleSaveRequest`, never `input`, `data`, `dto`, or `result`.
- When applying a naming fix, actively hunt for the same pattern in surrounding files — don't only fix what was cited.

## Imports

- Never star imports.
- Use import statements everywhere. FQNs only when there is an actual name conflict in the same file.

## Plain code

- Write plain code. Don't use a construct just because the language allows it: no long `&&`/`||` chains broken across
  lines, no `.not()` tacked onto a multi-line call, no clever one-liners. Name each condition in a `val`
  (`val dispatchAlreadyPosted = ...`) and combine the names (`return dispatchCarriesCost && !dispatchAlreadyPosted`).
  If a reader has to parse it twice, split it.
- Never `zip` two lists: it pairs by position, so correctness silently depends on both lists keeping the same order.
  Build the result from one list and look the partner up by key (`associateBy`, `getValue`), or map each element to
  its pair in a single pass.
- Cut lines at 120 characters. Up to 124 can be argued for; 125 is a no-no.
- `map.getValue(key)` when the key is expected to exist, never `map[key] ?: default`: a missing key should throw clearly.
- Use the utilities (`StringUtils`, `DateTimes`, `Decimals`) before writing your own.
- Avoid extension functions when a regular method would do.

## Comments

- Gotchas only: a hidden constraint, a workaround, a subtle invariant. Never restate what the code already says. If
  removing the comment wouldn't confuse a future reader, don't write it.
- No multi-line comment blocks or docstrings.
- A comment describes the code as it stands, never the change that produced it. Banned: what the code used to do, the
  old approach, how many call sites a migration touched, ticket or PR references, and dating words (`now`,
  `previously`, `used to`, `no longer`, `recently`, `this change`). That narrative belongs in the commit message.
- A rejected alternative may be named only to stop someone reverting to it, stated as a durable property:
  `@CreationTimestamp applies at INSERT, so the field is null after save()`, not "we switched off
  @CreationTimestamp because ~20 call sites needed saveAndFlush".
- State a rationale once, at the most relevant spot. If it spans a package, it goes in that package's README.
- Don't defend against an edit the compiler or type system already prevents (a reordering blocked by a data
  dependency, an elvis on a non-nullable type).
- Test comments name the invariant being guarded and what breaks if it regresses, not the bug that prompted the test.
- Prefer a name that carries the invariant over a comment. A bulk method that skips per-item validation because the
  caller validated the whole batch is `bulkInsertValidatedList(insertDtos: List<UnitConversionInsertDto>)`, not
  `bulkInsert` with a `// validation already happened upstream` comment. The name travels with every call site.

## Endpoints

- Endpoints are **thin delegators**. No mapping, projection, or assembler calls in the endpoint body.
- All that logic lives in services or fetchers.

## Authorization

- Keep authorization (`@PreAuthorize`) separate from request validation — never check caller permissions inside a service method that also validates the request's shape.
- If one endpoint method would need a dynamic/data-dependent authorization check, split it into multiple routes instead, so each route's `@PreAuthorize` stays a static expression.

## Enums and their converters

- An enum's JPA `AttributeConverter` lives in the same file as the enum, right below it. Never a separate `<Enum>Converter.kt`.
- When touching an enum that still has a separate converter file, move the converter into the enum's file and delete the old one.
- Display wording lives on the enum as a `label` property (`TaxCategory.STANDARD("STD", "Standard")`). Never put `.name` or `.code` in an error message, response label or screen text, and never keep a separate `<Enum>Messages` object or `when` over the enum to translate it.
- When touching a user-facing message that interpolates `.name` or `.code`, give the enum a `label` and use it.

## User-facing wording

Our users run small businesses: a cashier, a shop owner, a stock clerk. Every message, label, hint and screen text is
written for them, in the words they use at the till, not the words we use in the code.

- Say what happened and what to do next, in everyday terms. "This change has not taken effect yet, so you can still
  delete it" is good. "Only a default that has not started yet can be deleted" and "Constraint violation on
  org_tax_type_default_category" are not: the first still talks in our terms (default, started).
- Tell a short story with real dates, not a rule. Say what the user did and when, where we are today, and what happens
  next: "On 3 March you scheduled Zero rated to become the default tax category from 10 March. Today is 5 March, so it
  takes effect in 5 days. If you delete this, Standard stays the default." Use the actual names and dates, and say how
  long is left ("in 5 days", "tomorrow") instead of leaving the user to count. Refusals follow the same pattern: "This
  change took effect on 10 March, so it can no longer be deleted."
- Reuse the words already on the screen for the same thing ("default tax category", not "the tax category products
  start with"). Pick verbs that match the button: "Delete" removes, and "cancel" reads as closing the panel.
- Keep software words out of anything the user reads: ids, enum names and codes, table, row, record, entity, payload,
  null, endpoint, cache, sync, timeline. Use the thing they know: product, sale, supplier, receipt, tax, price, stock.
- Name the things the user acted on (the product, the tax, the supplier), not the field or the id.
- Explain consequences before a destructive action: why it is offered and what happens afterwards.
- Short sentences, no blame, no "invalid" or "illegal". Tell them what is needed ("Choose a payable account"), not
  what they got wrong.
- A message that reads like a log line or an exception is rewritten in the same change that touches it.

## YAML

- Two-space indentation. Fix any deviation found while editing.

## READMEs

- Package READMEs are doctrine. When renaming or refactoring anything in a package that has a README, update the README in the same change.
- Never leave stale class/method/field names behind in a README.
- Write in **canonical, timeless voice** — describe how the system behaves, not what was just done to it. A README is read long after the change that prompted it; it must read the same on day one and year three.
  - Never reference the current task, request, session, "this diff", "this change", or what was or wasn't asked for. That belongs in the commit message or PR description, not the doctrine.
  - Banned: "Not fixed here because it wasn't asked for", "Fixed as part of this change", "Per the user's request, this now...", "As requested,", "Status update:", "I added/changed/removed...".
  - Known gaps and deliberate non-fixes still belong in the doc, but state them as a property of the system: what's true, why it's true, and what would justify revisiting it — never as a note about the work session. Prefer the existing doc's own voice, e.g. "This is a known asymmetry, not an oversight to close ad hoc — revisit deliberately if/when X needs it," over "Not fixed here because it wasn't asked for."

## Parallel lists must stay in sync — enforce it, don't rely on memory

Whenever two independent lists are supposed to describe the same set of things (e.g. `TableNames`
constants vs. `registry-entries/` seed files), add a test that diffs them in both directions
(missing + orphaned) instead of trusting the next person to remember to update both. If a missing
entry is silent at runtime (no exception on the code path that would use it), also add a
`StartupCheck` (see `startup_checks/api/`) so a real deployment fails fast instead of shipping a
gap that's only found by accident. See `esrc-db`'s "Registry completeness" section for the
concrete instance of this pattern.

## Product tags

- Place every new domain package under the `core` or `retail` folder of its tier, and keep dependencies pointing at `core`: see `esrc-architecture`'s "Product tags" section.

## Related

Database, architecture and Kafka rules live in `esrc-db`, `esrc-architecture` and `esrc-kafka`. Project overview is in `CLAUDE.md`.
