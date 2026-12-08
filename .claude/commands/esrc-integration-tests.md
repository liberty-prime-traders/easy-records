# Easy Records — Integration Tests (Cucumber)

Apply these rules to every `.feature` file, step class, fixture or hook under `src/cucumberTest`. Read it before adding
a scenario. Unit-test rules are in `/esrc-unit-tests`; the harness reference is `src/cucumberTest/CUCUMBER_TESTING.md`.

---

## Decide first: does this belong here?

A scenario costs an HTTP round trip, a real Postgres and a per-scenario reset. Ask of every scenario:
**what does this prove that a mocked unit test cannot?** Keep it only if the answer is one of these:

- **Wire contract**: JSON binding, `Optional` update fields, status codes, the error message in the body.
- **Persistence**: the row is really written, and a following `GET` shows it (cache eviction after a write).
- **Database rules**: unique constraints, foreign keys, cascade and delete order.
- **Seeded data**: behavior that depends on rows every organization starts with.
- **Cross-domain flow**: one request that provisions or checks another domain's rows.
- **Atomicity**: a rejected request leaves nothing behind.

Everything else is a unit test: a validator branch, a guard clause, a message format, arithmetic. If a `*ValidatorTest`
already covers a rule, do not repeat it as a scenario.
Do not write unauthenticated-403 scenarios per feature: authentication is one cross-cutting rule, and a copy per endpoint multiplies with the suite.

## Before writing: find the unit-test gap

List the tests for the domain (`find src/test -ipath '*<domain>*'`) and read their names against the service. A rule with
no test (a guard in `update` or `delete`, a required field) gets a unit test in the same change. Unit tests own rules and
branches, integration tests own the seams. A bug a new test finds is fixed, not skipped.

## Layout

```
src/cucumberTest/resources/features/<tier>/<product>/<capability>.feature   one capability per file
src/cucumberTest/kotlin/cucumber/steps/<tier>/<product>/                    step classes, no logic beyond fixtures and ApiClient
src/cucumberTest/kotlin/cucumber/fixtures/<tier>/<product>/                 FixtureBuilder subclasses (create data through the API)
```

`<tier>` and `<product>` mirror `src/main/.../<tier>/business/<product>` (`organizations/retail`, `organizations/core`).
Keep a product folder flat; give a domain its own subfolder once it has several files of its own (`retail/unit/`
holds the unit group, unit value and bulk-import features, steps and fixtures). Glue is
picked up by package prefix, so a moved step class needs no registration.

Feature names describe business behavior, not endpoints.

## Scenario shape

- The title states the behavior and the outcome. Every claim in it is asserted: a title that says a name is freed
  reuses the name, one that says nothing is saved reads the data back, one that says a field is kept shows the stored
  value. Point at the line that proves each verb in the title, or shorten the title.
- Given = fixtures, When = the one request under test, Then = status, response, then a read-back. One behavior per
  scenario. Setup goes through the real endpoints, never SQL. The request under test is a raw
  `I POST to /path with payload:` so the wire shape is visible.
- A scenario that changes data ends with a database check as well as the response (`should exist in database with id
  ... and options:`, `should not exist ...` for a delete, `should match example:` when the id is only in the response).
  The same check after a rejected request proves the row is unchanged. A GET proves the cache, the database step proves
  the row.
- A sale session draft lives in Redis until it is confirmed, voided, abandoned or consolidated. A scenario that changes a
  session, or is refused while trying to, also checks the stored draft: `the Redis sale session {{saleSessionId}} holds:`
  (subset) or `holds exactly:` (list sizes count; an expected `[]` in the subset form matches any list and proves nothing).
  A scenario that ends the session checks `is not stored`. Assert the model's field names, not the response DTO's
  (`productLabel` is a response field only).
  A row count is not a row check: a scenario that reuses, matches or normalizes data (a spelling that resolves to an
  existing row, a derived key) also asserts the stored value, so "reused" means the stored name is unchanged and no
  second row exists. Outlines and bulk imports follow the same rule.
- Open every JSON doc string as `"""json` so the IDE colors it.
- JSON that wraps across lines (payloads, expected records, doc strings) puts each `{`, `}`, `[` and `]` on its own line,
  with the children indented one level. A one-line object stays on one line:

  ```
  {
    "additions": [
      {"locationProductId": "{{locationProductId:Milk}}", "quantityDispatched": 5}
    ]
  }
  ```
- Business data in the feature, never IDs. Reference created rows with `{{key}}` (latest) or `{{key->0}}`.
- Named fixture values use the same braces with a kind and a name: `{{taxType:VAT}}`, `{{jurisdiction:Province}}`. The
  kind is a key, so a new kind is one entry in `TransientKey`.
- Assert the exact message (`the response error message should be "..."`). A bare status on a 400 proves nothing about
  why. Bulk errors are asserted on `body` with `response contains details:`.
- Cucumber asserts one representative refusal per endpoint. When a validator's unit tests already assert every message,
  do not repeat each rejected value as a scenario or outline row: the unit tests own the messages, cucumber proves the
  refusal reaches the caller with the right status and message.
- Assert absence with `response contains no item with details:`. Where seeded data shares the list, count with a JSON
  path, not a list size.
- A table holds only the values that vary, in small columns; the JSON shape stays in the doc string with `<column>`
  placeholders. Rows that need a different payload shape are separate scenarios, not one table of whole payloads.
  Keep a title to what a reader needs to tell scenarios apart; the rest is in the steps.
- A rule that holds across many inputs is one `Scenario Outline`, not one scenario per input. Use it for matching rules
  and for rejected values that share an outcome, unless unit tests already assert every refusal (then one
  representative, above). Pick rows that differ in kind (separator, case, no separator,
  punctuation), never two rows through the same branch. Put the varying value in the payload and the expected message.
  A rule over seeded data gets one row per seeded row.
- `{"field": null}` in expected JSON only matches if the response writes the null. Prefer a populated field.
- A timestamp the scenario cannot know (`endOn`, `createdOn`) is asserted with `{{offsetDateTime}}`, a regex for an
  ISO offset date-time, never a loose `"^.+$"`. It works only inside JSON expectations, where regexes are matched. To
  prove a stored timestamp did not change, remember it from the row and compare it with the stored value afterwards:
  `X should match example, remembering its "endOn" as "firstEndOn":` takes a one-row example and stores the field.
- `{dataSourcePackage}` matches any text, so a new database step whose wording starts like an existing one makes both
  match. Extend an existing step with a suffix after its fixed words instead.

## State and cleaning

Before every scenario `TestHooks` truncates all non-protected tables, then re-creates what a real organization has: the
default feature, an open fiscal period and the output of every `OrgDataSeeder` (through the seed-defaults endpoint, with
an inline `AsyncExecutor`). A new seeder is picked up automatically. Do not seed in a step. Scenarios run as the
organization user by default.

- Fixed-name fixtures are fine, because the tables are empty every scenario.
- The reset is the expensive part. A feature whose scenarios are independent may carry `@shared-state`: the first scenario
  resets, the rest keep the data. Never tag a feature whose Background creates fixed-name data.

### Protected state and the features that change it

What a real organization has from the day it is created (its founder as organization admin and member, its modules) is
protected from the reset, so the generic scenario starts with it and needs no step to rebuild it. Protected tables
(`TestDatabaseCleaner.PROTECTED_TABLES`). Memberships are re-asserted before each scenario
(`ensureDefaultMemberships`), which also undoes a scenario that ended one. The founder admin record is set once at
startup, because only a tagged feature changes it.

- Never let the generic case pay for a special one. A feature that changes protected state carries a tag, and an `@After`
  hook restores the defaults for that feature only: `@changes-modules` (`ModuleStateSeeder.restoreDefaultModules`) and
  `@changes-organization-admins` (`OrganizationAdminSeeder.restoreFounderAsOnlyAdmin`). Another protected table that
  scenarios change gets its own tag and hook the same way.
- Protecting a table is not enough on its own: rows a scenario adds survive into later scenarios and break exact-record
  assertions there. Tag the culprit, restore in its `@After`, and write its expectations with the protected rows included
  (a feature that adds an admin asserts the founder row plus the new one).
- A fixture that only sets state does not go through an endpoint as an elevated user. `the module X is active` writes the
  grant through `ModuleStateSeeder`, so it needs no token. Authenticate as the platform admin only when the endpoint or
  permission is what the scenario tests, or when a platform-level fixture endpoint requires it. A fixture step that must
  elevate runs through `AuthContext.runAsPlatformAdmin { }`, which puts the caller's token back; never end it with
  `initialize()`.
- Order matters when a step needs an elevated token: a location step resets the scenario's identity unless it restores
  it, so authenticate after any step that does not.
- A module the default organization lacks (`LOANS`, `TAXES`) is switched on with `Given the module X is active` in the
  feature's Background, and the feature carries `@changes-modules`.

## Fixtures and steps

- A fixture builder extends `FixtureBuilder<InsertDto>`, supplies `endpoint` and `defaultDto()`, and its step stores the
  new id under a `TransientKey`. Defaults must pass the validator.
- Prefer selecting a seeded row over creating a chain of prerequisites just to get an id.
- A step creates one kind of thing. Add a named variant before adding a table.
- Name the fixtures a scenario asserts on (`a product group named "Dairy" exists`) instead of `a product group exists`
  plus a default-name expectation: the feature then states its own data.
- Steps contain no assertions about other domains. Row checks belong in `Then` steps or follow-up requests.
- One registry per domain. Jurisdiction types, jurisdictions and tax types are separate domains, so each has its own
  registry (`JurisdictionFixtureRegistry`, `TaxTypeFixtureRegistry`). A single registry that mixes domains couples their
  state (the jurisdiction builder's "latest type" slot lived in the tax registry) and makes token resolution unclear.
  Request steps resolve every registry they depend on.
- A step never turns a bare name into an id behind the reader's back. Every argument or table cell that is a foreign key
  is written in the feature as its placeholder (`{{paymentMethodId:Till}}`, `{{locationProductId:Milk}}`,
  `{{supplierId:Acme}}`, `{{unitValue:dz}}`) and the step resolves it with `InjectContext.injectId`/`inject`. Creating a
  fixture by name (`a product named "Milk" exists`) is not a lookup and stays as it is.
- To refer to a line created by a table step, name the row in an optional `line` column (`{{deliveryLineId:D1}}`,
  `{{deliveryLineReference:D1}}`); do not add a second step that fetches it back.
- A line that a raw request creates is named by a step that adds it, with the placeholder of the product as its input:
  `I add "{{locationProductId:Milk}}" to the draft transfer "{{transferReference}}" as line "M1" with quantity 5` names
  the one new line, and later requests write `{{stockTransferLineReference:M1}}`. A step that finds a line by a product
  name is a bare-name lookup: do not add one. Use a database match on `locationProductId` when a check only needs the
  product, and `response contains details:` when it needs the line.
- Pair two lists by key (`associateBy`, `getValue`), never `zip`; `.claude/instructions.md` forbids it.
- A feature's name and comments describe its fixture and what it proves. They never cite a session, a manual script or
  a test number.

## Request steps

One generic step set sends every request (`RequestSteps`). The method is `GET|POST|PUT|DELETE|PATCH`, the path may carry
`{{key}}` placeholders and a query string (`/path?key=value`).

| Intent | Write | Notes |
|--------|-------|-------|
| Read | `I GET from /path` | Any method accepts `to`, `from` and `into`; the table gives the wording to use. |
| Create or act | `I POST to /path` or `I POST to /path with payload:` | No payload for actions such as `/confirm`. |
| Replace or update | `I PUT into /path with payload:` | |
| Remove | `I DELETE from /path` or `I DELETE from /path with payload:` | A body is allowed when the endpoint takes one (`{"identity": ..., "voidReason": ...}`). |
| Query parameters | `I GET from /path with query parameters:` plus a two-column table | `with matrix parameters:` appends `;key=value`. |
| Race | `I POST to /path twice at the same time with payload:` | For concurrency and idempotency rules. |

- Wording: GET from, POST to, PUT into, DELETE from.
- The request under test is a raw step like these; setup uses the named fixture steps.
- Read the status and body in the following `Then` steps; an `And I remember the response field "x" as "key"` right
  after a request keeps a value for later placeholders.

## Sweep, don't patch

When the user (or a review) finds a defect, fix its whole class in the same change, not the one place it was seen:

1. Name the class in one sentence (for example "a step resolves a name to an id implicitly").
2. Grep every feature, step, fixture and unit test in the repo for it, including files you did not touch.
3. Fix every instance, or list the ones you cannot fix together with the reason. A list is not a substitute for
   fixing the rest.
4. Add the rule to this skill so it is not found a third time.

Report the sweep: the grep used, how many places, how many fixed.

## Gotchas

- Update DTOs use `Optional`, and `applyTo` decides what `null` means. An omitted field keeps the stored value;
  `StringUtils.useIfProvided` clears a string on explicit `null` or blank. Read `applyTo` before writing a clearing scenario.
- An update validator can still require fields. Read it before writing the payload.
- Values derived at creation (codes, keys) are not re-derived on rename. Before a scenario reuses a name or code, ask
  what else was derived from it.
- A request body built from a DTO serializes every public property. A derived property needs `@get:JsonIgnore`.
- Database steps pick the schema from the entity's package. Entity names are the class name without `Entity`, words
  joined by `_`.
- `testcontainers.reuse` keeps Postgres between runs. A schema or seed change needs the containers removed.
- Search services return every row and ignore the text while the table is at or below
  `esr.product-search.client-side-filter-threshold`. The harness pins it to 0 so scenarios reach the SQL.
- The first page of a paged search sends `"previousCursor": ""`. The query builders take a non-null cursor, so `null`
  throws a NullPointerException.
- Read the endpoint before asserting its status: the success code is whatever `@ResponseStatus` or the return type
  says (a `Unit` handler is 200 unless annotated), never an assumption from another endpoint.
- Organization membership: the reset used to truncate `organization_user`, so the default organization user got 403 on
  member-gated endpoints (`isOrganizationMember`). The table is now protected and the initializer adds the membership
  (`OrganizationMembershipSeeder`). Platform admins are not members either. A step that needs a lookup the user cannot
  make goes through a platform-admin endpoint, then restores the caller's own token, not the default user.
- A scenario that waits on Kafka asserts on state the consumer wrote, polled with Awaitility. A timeout has three
  suspects, in this order: the event left before the commit (publish only `AFTER_COMMIT`), a cache that lives outside
  the cache manager (the harness clears all through `CacheClearService`), the consumer threw (read its log first).
- A step that reads state an async consumer writes (ledger rows, stock, postings) must wait until that state exists. The
  polling helper retries assertion errors only, so a read that throws something else on an empty result (`single()`,
  `first()`, `getValue`) fails the scenario at once. Assert the rows are present first, then read them.
- Wait on the last effect the scenario reads, not the action it just took. A report that depends on async delivery needs
  a step such as `I should have 6 on hand` before the report request.
- A step in a shared steps file runs in every feature that uses it. Before changing one, grep its users, and keep the
  change to a precondition or an assertion that cannot alter what other features see.
- Do not close a seeded past fiscal period in a scenario: other features post into past dates. Close only the current
  open period, which the reset recreates for the next scenario. In a `@shared-state` feature the reset does not run, so
  do not close it there either.
- Take dates from `DateTimes`, never `LocalDate.now()` or `ZoneOffset.UTC`, in steps, fixtures and unit tests alike. A
  rule about "today" must use the organization's today.
- A step that fails to parse a response hides the cause. Check the status first and put the body in the failure message.
- `{path}` and `{databaseId}` match `\S+`, so a placeholder with a space (`{{product:Whole Milk}}`) breaks the step. Name
  a fixture that lands in a path with one word (`Milk`); placeholders with spaces are fine inside JSON doc strings.
- A refusal that lists several problems sends a short headline as `message` and the problems as a list in `body`
  (`BlockedChangeException`, barcode conflicts). Assert the headline with `the response error message should be` and
  the list with `response contains details:`; never build one long message to assert.
- A closing quote missing from an expected message (`'extra-long-group-nam-base'`) cost a run. Copy exact strings from
  source; never retype them.
- `KAFKA_ENABLED=false` in the developer environment swaps in a no-op producer. The initializer pins `esr.kafka.enabled`,
  topic auto-creation and listener auto-startup.
- A lane that fails 200 scenarios within seconds means the Docker daemon is down.
- A fix to one feature for a wrong status is not done until the suite is grepped for the same endpoint and status (the
  bulk-import 204 lived in two features).
- A failing scenario is a finding first: decide whether the product or the scenario is wrong before editing either. Do
  not weaken an assertion to make it pass.

## End-user readability

Features are read by people who run the product, not only by engineers. A scenario passes only if a non-technical reader
can tell what happened from its response and database checks alone:

- The response shows the business figures the title is about: amounts, running balances, status, direction (owes us or
  we owe), dates, and the names of the things acted on. Ids, timestamps and internal enums are not enough on their own.
- A history or ledger list shows each row's amount and running figure, so the rows read as a story (a loan of 100.00,
  then a repayment of 60.00 leaving 40.00 owed).
- Keep a property when it carries meaning for that reader. Pruning to "only what the title names" is not enough when the
  title is about a row: a row with no numbers says nothing.
- Values come from the scenario's own steps or from fixtures and code you can name. Never guess.
- Judge with the question: would a non-technical reader know what this scenario shows from the response alone? If not,
  add the figures the title needs, not ids.

## Score before running

Score every touched `.feature` file by hand out of 10, one point per item. **8 or more passes. Items 1 and 2 are gates:
a wrong expected status or message fails the run, so a file that misses either is rejected whatever its score.** Fix
anything under 8/10 before it runs, and write the score in the final message
(`score 9/10 (missed 6: two outline rows hit the same branch)`).

| # | Item | How to check |
|---|------|--------------|
| 1 | **Gate.** Every expected status matches the endpoint | Open the endpoint: `@ResponseStatus`, else the return type (a `Unit` handler is 200). Write the endpoint's code beside each status you assert. When one is wrong, grep the whole suite for the same endpoint and status. |
| 2 | **Gate.** Every expected message and body matches the code | Copy the string from the validator or service, never retype it. Quotes, punctuation and position numbers count. |
| 3 | Data-changing scenarios end with a database check; rejected ones prove the row is unchanged | Look for scenarios with POST/PUT/DELETE and no database or ledger step. |
| 4 | Every claim in a title is asserted | Read each verb in the title and point at the line that proves it. |
| 5 | Business data in the feature, named fixtures, no ids, no SQL setup | `grep -n 'INSERT\|UPDATE' <feature>` finds SQL setup. |
| 6 | Tables hold only varying values; outline rows differ in kind, none repeat a branch | Read each Examples table. |
| 7 | Nothing a unit test already covers; no unauthenticated-403 scenario | `find src/test -ipath '*<domain>*'`; `grep -n 403 <feature>` finds the unauthenticated case. |
| 8 | Formatting: `"""json` doc strings, wrapped JSON with each brace on its own line, no line over 125 columns | The two commands below, then read each wrapped doc string. |
| 9 | Harness assumptions hold (see Gotchas) | Read the list and tick each that applies. |
| 10 | Asynchronous scenarios poll state the consumer wrote and name what could race | Awaitility on the written state, with the three timeout suspects in Gotchas in mind. |

Two items are quick to check with a command: lines over 125 columns (`awk 'length($0)>125' <feature>`) and doc strings
opened without `json` (`grep -n '^ *"""$' <feature>`). Item 9 is the Gotchas list above; item 10 is its Kafka entries.
When a scenario fails for a reason that applies beyond it, add a line to Gotchas and grep the suite for the same mistake
before declaring it fixed.

## Never guess an expected value

Every expected status, message, number and format comes from reading the code path that produces it. A guess dressed as
a substring match (`should contain "Amount must be greater than zero"`) is still a guess. For each expectation, before
writing it:

1. Find the line that throws or returns it and copy the text, including punctuation and interpolated parts.
2. Trace every value in it to its formatter. Money in a message goes through `DisplayFormatters.formatCurrency`
   (`KES 30.01`), displayed amounts in responses through `MoneyDisplay`, counts through `DisplayFormatters.pluralize`,
   quantities through `formatQuantity`. A raw `BigDecimal` prints at whatever scale it carries (`30.0000` from a view,
   `30.01` from `PositiveMoney`). If the product prints a raw value in a user-visible message, that is a product bug:
   fix it with the project formatter and a unit test, then assert the formatted text.
3. Trace the order of checks. Validation stops at the first failing rule: `Money.of` rejects a negative before
   `PositiveMoney` requires a positive, so `-5.00` answers "Amount must not be negative" and `0.00` answers "Amount must
   be greater than zero".
4. Values you cannot know in advance (references, ids, dates) are placeholders (`{{loanReference}}`, `{{repaymentReference}}`,
   `{{today}}`), and the step is `the response error message should be`, which injects them. Do not weaken to `contain`
   because a reference is unknown; store it and inject it.
5. If a rule cannot be traced in the time available, do not write the scenario. List it as skipped in the report.
6. Never copy an expected value from an older feature or a summary. They go stale (`30.0100` was never printed).

A scenario asserting something a unit test already proves (a ledger group's null location is covered by
`LedgerPostingServiceOrgLevelTest`) is not written. The harness sends the default location header on every request, so an
organization-level effect cannot be observed through it.

## Kotlin in steps, fixtures and tests

Open `.claude/instructions.md` before writing any Kotlin; it is not optional. The checks that were missed:

- Lines at most 120 columns (feature files keep 125).
- Imports, never inline FQNs (`java.util.UUID.fromString`). Ask before using one.
- No unchecked casts (`as MutableMap<String, Any>`); read typed (`jacksonObjectMapper().readValue<MutableMap<String, Any>>`).
- Verbose names for variables, lambda parameters and methods: `statusCode`, not `it`; `loanCreateRequest`, not `body`.
- Name each condition in a `val` instead of chaining `&&`/`||` or stacking calls in one expression; no `zip`.
- `getValue(key)` over `map[key] ?: default` when the key must exist.
- Comments state a gotcha, never what the code says or what changed.

Before handing over Kotlin: `awk 'length($0)>120' <file>` and a grep for `java\.|kotlin\.` outside imports.

## Coverage: keep unit and integration complementary

Verify a package with `/esrc-coverage-loop <domain> [tier]`, or by hand with `./scripts/verify.sh <domain> [tier]`
(add `--mutate` for PIT). The loop sweeps, judges the overlap, writes the missing tests and re-checks. Cucumber owns
wiring and cross-domain flows; unit tests own branches and edge cases.

## Finish

Run the touched feature files (from the IDE), then their folder, then the whole lane, and read the failure body before
editing. Both lanes split the features among parallel workers and set their own tag expression (`not @ignore`).

```bash
./scripts/cucumber.sh folder <path under features>[,<path>...] 4
./scripts/cucumber.sh regression
```
