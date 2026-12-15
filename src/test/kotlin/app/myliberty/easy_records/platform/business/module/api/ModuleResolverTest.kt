package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.platform.business.module.ModuleGrantEntity
import app.myliberty.easy_records.platform.business.module.ModuleGrantMapper
import app.myliberty.easy_records.platform.business.module.ModuleGrantRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

class ModuleResolverTest {

    private val organizationId = UUID.randomUUID()
    private val shopLocationId = UUID.randomUUID()
    private val storedGrants = mutableListOf<ModuleGrantEntity>()

    private val moduleGrantRepository = mock(ModuleGrantRepository::class.java).also { repository ->
        `when`(repository.findByOrganizationIdAndRevokedAtIsNull(organizationId)).thenAnswer { storedGrants.toList() }
    }

    private val moduleGrantMapper = object : ModuleGrantMapper {
        override fun toDomainDto(moduleGrantEntity: ModuleGrantEntity) = ModuleGrant(
            module = moduleGrantEntity.module,
            locationId = moduleGrantEntity.locationId,
            createdOn = GRANTED_ON,
            createdById = GRANTED_BY,
            revokedAt = null,
            revokedBy = null,
        )
    }

    private val moduleResolver = ModuleResolver(moduleGrantRepository, moduleGrantMapper)

    @Test
    fun `held at any location lists the modules granted to locations and leaves out organization modules`() {
        storedGrants.add(ModuleGrantEntity(organizationId, null, Module.ACCOUNTING))
        storedGrants.add(ModuleGrantEntity(organizationId, shopLocationId, Module.SALES))

        assertEquals(setOf(Module.SALES), moduleResolver.heldAtAnyLocation(organizationId))
    }

    @Test
    fun `held at any location is empty when only the organization holds modules`() {
        storedGrants.add(ModuleGrantEntity(organizationId, null, Module.ACCOUNTING))
        storedGrants.add(ModuleGrantEntity(organizationId, null, Module.INVENTORY_MANAGEMENT))

        assertEquals(emptySet<Module>(), moduleResolver.heldAtAnyLocation(organizationId))
    }

    @Test
    fun `held at any location lists a module once when several locations hold it`() {
        storedGrants.add(ModuleGrantEntity(organizationId, shopLocationId, Module.SALES))
        storedGrants.add(ModuleGrantEntity(organizationId, UUID.randomUUID(), Module.SALES))

        assertEquals(setOf(Module.SALES), moduleResolver.heldAtAnyLocation(organizationId))
    }

    private companion object {
        val GRANTED_ON: OffsetDateTime = OffsetDateTime.parse("2026-01-01T08:00:00Z")
        val GRANTED_BY: UUID = UUID.randomUUID()
    }
}
