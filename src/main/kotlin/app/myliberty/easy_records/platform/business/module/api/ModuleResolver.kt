package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.configuration.cache.TenantCachesClearedEvent
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cross_tier.core.module.ModuleScope
import app.myliberty.easy_records.platform.business.module.ModuleGrantMapper
import app.myliberty.easy_records.platform.business.module.ModuleGrantRepository
import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID

@Component
class ModuleResolver(
    private val moduleGrantRepository: ModuleGrantRepository,
    private val moduleGrantMapper: ModuleGrantMapper,
) {

    private val log = LoggerFactory.getLogger(ModuleResolver::class.java)

    private val activeGrantsByOrganizationId: Cache<UUID, List<ModuleGrant>> = Caffeine.newBuilder()
        .maximumSize(MAXIMUM_CACHED_ORGANIZATIONS)
        .expireAfterWrite(Duration.ofMinutes(CACHE_MINUTES))
        .build()

    fun organizationModules(organizationId: UUID): Set<Module> =
        activeGrants(organizationId).filter { it.locationId == null }.map { it.module }.toSet()

    fun locationModules(organizationId: UUID, locationId: UUID): Set<Module> =
        activeGrants(organizationId).filter { it.locationId == locationId }.map { it.module }.toSet()

    fun heldAtAnyLocation(organizationId: UUID): Set<Module> =
        activeGrants(organizationId).filter { it.locationId != null }.map { it.module }.toSet()

    fun organizationHolds(module: Module): Boolean =
        module in organizationModules(SessionContextProvider.getOrganizationId())

    fun locationHolds(module: Module): Boolean {
        val organizationId = SessionContextProvider.getOrganizationId()
        return module in locationModules(organizationId, SessionContextProvider.getLocationId())
    }

    fun holds(module: Module): Boolean = when (module.scope) {
        ModuleScope.ORGANIZATION -> organizationHolds(module)
        ModuleScope.LOCATION -> locationHolds(module)
    }

    fun grantsOf(organizationId: UUID): List<ModuleGrant> = activeGrants(organizationId)

    fun evict(organizationId: UUID) {
        activeGrantsByOrganizationId.invalidate(organizationId)
    }

    @EventListener
    fun onTenantCachesCleared(tenantCachesClearedEvent: TenantCachesClearedEvent) =
        evict(tenantCachesClearedEvent.organizationId)

    private fun activeGrants(organizationId: UUID): List<ModuleGrant> =
        activeGrantsByOrganizationId.get(organizationId) { loadActiveGrants(organizationId) }

    private fun loadActiveGrants(organizationId: UUID): List<ModuleGrant> {
        val grants = moduleGrantRepository.findByOrganizationIdAndRevokedAtIsNull(organizationId)
            .map { moduleGrantMapper.toDomainDto(it) }
        val organizationGrants = grants.filter { it.locationId == null }
        val heldModules = organizationGrants.map { it.module }.toSet()
        organizationGrants.forEach { grant ->
            val missingModules = grant.module.requires - heldModules
            if (missingModules.isNotEmpty()) {
                log.warn("Organization $organizationId holds ${grant.module} without required $missingModules")
            }
        }
        return grants
    }

    private companion object {
        const val MAXIMUM_CACHED_ORGANIZATIONS = 10_000L
        const val CACHE_MINUTES = 30L
    }
}
