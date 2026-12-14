Perform a deep code review of the current branch changes.

1. Load project context by invoking the `/esrc-conventions` and `/esrc-architecture` skills. Use their rules as the authoritative standard for project-specific findings below.
2. Run `git diff HEAD~1` (or `git diff main...HEAD` if on a feature branch) to get the full diff.
3. Analyze the diff across these five dimensions:
   - **Logic Gaps** — incorrect assumptions, missing edge cases, wrong ordering, race conditions, data integrity issues
   - **Performance** — N+1 queries, unbounded loops, unnecessary full-table loads, missing indexes for query patterns, lock contention
   - **Clean Code** — redundant try/catch that only rethrows, duplicated business logic, misleading names, dead fields
   - **Architecture** — cross-domain boundary violations (per ArchitectureTest rules), wrong layer placement, tight coupling between layers that should communicate via api packages only
   - **Anti-patterns** — denormalized running totals without proper concurrency control, empty consumers with TODOs in production paths, overly specific service names, platform-specific SQL types in a project targeting a different DB
   - **Easy Records Conventions & Architecture** — violations of the rules loaded from `/esrc-conventions` and `/esrc-architecture`: abbreviated names, param names that don't match their type, star imports, fat endpoints, LocalDate.now() / ZoneOffset.UTC usage, cross-domain imports outside `api/`, Kafka processors missing `shouldProcess` or idempotency constraint, UpdateDto misuse, MapStruct O(n) mapper calls, stale READMEs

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

7. Number everything so the user can cite it as `A.1` or `A.1.2`:
   - Letter each section header in the order above (`## A. Logic gaps`, `## B. Performance`, …). Every section keeps
     its letter even when it has no findings, so letters never shift between runs.
   - Number the findings within a section `1.`, `2.`, … Restart at 1 in each section.
   - Number a finding's sub-points `1.1`, `1.2`, … only when it has sub-points worth citing. Nest no deeper than needed.
   - Cite other findings by their full reference (`see A.2`), and use the same references in the chat summary.

Be blunt. Skip findings that are trivially cosmetic.
