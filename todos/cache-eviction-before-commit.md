# Cache entries can be refilled with old data before a transaction commits

**Status:** Open. Found reviewing the tax rate rules. The tax rate rules now read rows in the caller's transaction, so
they are not exposed, but every other `@Cacheable` / `@CacheEvict` pair is.

---

## The problem

`@CacheEvict` runs when the method returns, which is before the surrounding transaction commits. A reader that calls
the cached method between the evict and the commit misses, loads the old rows from the database and stores them
again. The entry then stays stale until the next write. Nothing in `TenantCacheConfig` makes the caches aware of
transactions.

It matters wherever a rule is decided from a cached list while holding an advisory lock: the lock is released at
commit, so the next lock holder can read the entry a concurrent reader just refilled with the old data.

## Why a global switch is not enough

- Spring's `TransactionAwareCacheManagerProxy` moves puts and evicts to after the commit. A write followed by a read of
  the same cached method in one transaction then returns the old entry (read-your-writes breaks), and the codebase
  does this in many services.
- Evicting twice (at once, and again after the commit) keeps read-your-writes and clears what a concurrent reader
  refilled. A small window stays: the lock is released at commit, a moment before the after-commit evict runs.
- Cache locks (one lock per cache key held until the commit) would close the window but block every reader of a hot
  entry for the length of a writing transaction.
- `TenantCacheEvictor` casts the cache to `CaffeineCache`, so any decorator has to keep that type reachable.

## Proposed direction

1. List the cached methods whose callers decide a rule from the result under an advisory lock. Those read the database
   in the locked transaction (as `TaxRateLookup` does) and need nothing else.
2. For the rest, wrap the cache manager so that an evict also registers an after-commit evict of the same key, and test
   it with two concurrent transactions.
3. Decide whether the remaining window needs a lock handover that waits for the after-commit evict.

## Open questions

- Which cached methods are read under a lock today? A search for `@Cacheable` callers inside `@Transactional` methods
  that call `acquire` finds them.
- Is the after-commit evict acceptable for the location datasource, which has its own transaction manager?
