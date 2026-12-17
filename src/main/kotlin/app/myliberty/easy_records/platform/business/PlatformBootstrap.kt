package app.myliberty.easy_records.platform.business

import app.myliberty.easy_records.configuration.cache.CacheNames
import app.myliberty.easy_records.configuration.session.ServiceAccountContext
import app.myliberty.easy_records.util.enums.ServiceAccount
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.cache.CacheManager
import org.springframework.stereotype.Component

@Component
class PlatformBootstrap(
    private val platformDataSeeders: List<PlatformDataSeeder>,
    private val cacheManager: CacheManager
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        ServiceAccountContext.runWithServiceAccount(ServiceAccount.REFERENCE_DATA_SEEDER) {
            platformDataSeeders.forEach { it.seed() }
        }
        SEEDED_CACHE_NAMES.forEach { cacheManager.getCache(it)?.clear() }
    }

    private companion object {
        // Seeders write through repositories, which bypass the cache annotations.
        val SEEDED_CACHE_NAMES = listOf(
            CacheNames.TAX_TYPE,
            CacheNames.JURISDICTION_TYPE,
            CacheNames.JURISDICTION,
            CacheNames.JURISDICTION_TAX_TYPE
        )
    }
}
