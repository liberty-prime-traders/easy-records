package app.myliberty.easy_records.platform.business

import app.myliberty.easy_records.configuration.cache.CacheNames
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.util.enums.ServiceAccount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.cache.Cache
import org.springframework.cache.CacheManager

class PlatformBootstrapTest {

    private val cacheManager = mock(CacheManager::class.java)

    @Test
    fun `every seeder runs in the given order as the reference data seeder account`() {
        val seededBy = mutableListOf<Pair<String, Any?>>()
        val seeders = listOf("first", "second").map { seederName ->
            object : PlatformDataSeeder {
                override fun seed() {
                    seededBy += seederName to SessionContextProvider.getSession().systemUserId
                }
            }
        }

        PlatformBootstrap(seeders, cacheManager).run(DefaultApplicationArguments())

        val seederUserId = ServiceAccount.REFERENCE_DATA_SEEDER.uniqueId
        assertEquals(listOf("first" to seederUserId, "second" to seederUserId), seededBy)
    }

    @Test
    fun `the caches the seeders bypass are cleared after seeding`() {
        val taxTypeCache = mock(Cache::class.java)
        `when`(cacheManager.getCache(CacheNames.TAX_TYPE)).thenReturn(taxTypeCache)

        PlatformBootstrap(emptyList(), cacheManager).run(DefaultApplicationArguments())

        verify(taxTypeCache).clear()
    }
}
