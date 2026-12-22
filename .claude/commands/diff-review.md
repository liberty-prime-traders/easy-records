Perform a deep code review of the current branch changes.

1. Load project context by invoking the `/esrc-conventions` and `/esrc-architecture` skills. Use their rules as the authoritative standard for project-specific findings below.
   Then read the changed paths and also invoke every skill that matches what the diff touches, and judge the diff
   against it too:
   - `/esrc-wording` — any user-facing string: messages, labels, hints, descriptions, enum `label`s, feature-file
     expectations of those strings.
   - `/esrc-unit-tests` — any file under `src/test`.
   - `/esrc-integration-tests` — any file under `src/cucumberTest` (features, steps, fixtures).
   - `/esrc-db` — Liquibase changelogs, entities, repositories, `TableNames`, registry entries.
   - `/esrc-kafka` — events, producers, processors, consumers, retry or DLT logic.
   Skip a skill the diff does not touch. Also check that new or changed behavior has matching unit tests and, where it
   crosses an endpoint, a cucumber scenario.
2. Run `git diff HEAD~1` (or `git diff main...HEAD` if on a feature branch) to get the full diff.
3. Analyze the diff across these five dimensions:
   - **Logic Gaps** — incorrect assumptions, missing edge cases, wrong ordering, race conditions, data integrity issues
   - **Performance** — N+1 queries, unbounded loops, unnecessary full-table loads, missing indexes for query patterns, lock contention
   - **Clean Code** — redundant try/catch that only rethrows, duplicated business logic, misleading names, dead fields
   - **Architecture** — cross-domain boundary violations (per ArchitectureTest rules), wrong layer placement, tight coupling between layers that should communicate via api packages only
   - **Anti-patterns** — denormalized running totals without proper concurrency control, empty consumers with TODOs in production paths, overly specific service names, platform-specific SQL types in a project targeting a different DB
   - **Easy Records Conventions & Architecture** — violations of the rules loaded from `/esrc-conventions`, `/esrc-architecture` and every other skill loaded in step 1 (wording, unit tests, integration tests, db, kafka, sale, purchase): abbreviated names, param names that don't match their type, star imports, fat endpoints, LocalDate.now() / ZoneOffset.UTC usage, cross-domain imports outside `api/`, Kafka processors missing `shouldProcess` or idempotency constraint, UpdateDto misuse, MapStruct O(n) mapper calls, stale READMEs

4. For each finding, include:
   - The specific file path and line number
   - A concise description of the problem
   - Why it matters (correctness, scalability, maintainability)

5. If `./.claude-local/claudesomemdfile.md` already exists from a prior run, re-verify each of its
   findings against the current code before writing the new report — re-read the cited file/lines and
   confirm the problem still exists. Drop any finding that's been fixed since; never carry a stale
   finding forward. The report you save should read as a clean, current review, not an accumulating
   backlog.

6. Save the full report to `./.claude-local/claudesomemdfile.md`, organized by the five sections above.

7. Label everything so the user can cite it as `A.1` or `A.1.2`. Labels are plain bold text, never markdown list
   syntax: a list renumbers itself in the preview and closes the gaps left by removed findings.
   - Letter each section header in the order above (`## A. Logic gaps`, `## B. Performance`, …). Every section keeps
     its letter even when it has no findings, so letters never shift between runs.
   - Start each finding as its own paragraph with its full label in bold (`**A.1** Title.`, `**A.2** Title.`), numbered
     from 1 within each section. Never write `1.` or `- `.
   - Label a finding's sub-points `A.1.1`, `A.1.2`, … only when it has sub-points worth citing. Nest no deeper than needed.
   - Cite other findings by their full reference (`see A.2`), and use the same references in the chat summary.

Be blunt. Skip findings that are trivially cosmetic.
