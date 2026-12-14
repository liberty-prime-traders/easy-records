package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cross_tier.core.module.SignupTemplate
import app.myliberty.easy_records.platform.business.module.ModuleGrantEntity
import app.myliberty.easy_records.platform.business.module.ModuleGrantMapper
import app.myliberty.easy_records.platform.business.module.ModuleGrantRepository
import app.myliberty.easy_records.platform.business.module.OrganizationSignupTemplateRepository
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import java.util.UUID

class ModuleGrantServiceTest {

    private val organizationId = UUID.randomUUID()
    private val locationId = UUID.randomUUID()
    private val userId = UUID.randomUUID()

    private val storedGrants = mutableListOf<ModuleGrantEntity>()
    private val activations = mutableListOf<Module>()
    private var taxesRemovable = true

    private val moduleGrantRepository = mock(ModuleGrantRepository::class.java).also { repository ->
        `when`(repository.findByOrganizationIdAndRevokedAtIsNull(organizationId)).thenAnswer {
            storedGrants.filter { it.revokedAt == null }
        }
        `when`(repository.findByOrganizationIdOrderByCreatedOnDesc(organizationId)).thenAnswer {
            storedGrants.sortedByDescending { it.createdOn }
        }
        `when`(repository.save(any(ModuleGrantEntity::class.java))).thenAnswer { invocation ->
            invocation.getArgument<ModuleGrantEntity>(0).also { storedGrants.add(it) }
        }
    }

    private val signupTemplateRepository = mock(OrganizationSignupTemplateRepository::class.java)
    private val moduleGrantMapper = object : ModuleGrantMapper {
        override fun toDomainDto(moduleGrantEntity: ModuleGrantEntity) = ModuleGrant(
            moduleGrantEntity.module, moduleGrantEntity.locationId, moduleGrantEntity.requiredCreatedOn(),
            moduleGrantEntity.requiredCreatedById(), moduleGrantEntity.revokedAt, moduleGrantEntity.revokedBy
        )
    }

    private val moduleResolver = ModuleResolver(moduleGrantRepository, moduleGrantMapper)

    private val lifecycles = listOf(
        object : ModuleLifecycle {
            override val module = Module.ACCOUNTING
            override fun onActivate() { activations.add(Module.ACCOUNTING) }
        },
        object : ModuleLifecycle {
            override val module = Module.TAXES
            override fun checkRemovable() {
                if (!taxesRemovable) throw LibertyGenericException(TAXES_STILL_ACTIVE)
            }
        },
    )

    private val moduleGrantService = ModuleGrantService(
        moduleGrantRepository, moduleGrantMapper, moduleResolver, signupTemplateRepository, lifecycles
    )

    @BeforeEach
    fun signIn() {
        SessionContextProvider.setSession(SessionContext(systemUserId = userId))
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    private fun heldAtOrganization() = moduleResolver.organizationModules(organizationId)

    @Test
    fun `activating a module whose requirement is missing is rejected with the missing module named`() {
        val exception = assertThrows(ModuleRuleException::class.java) {
            moduleGrantService.activateOrganizationModule(organizationId, Module.TAXES)
        }

        assertEquals("Requires Accounting", exception.message)
        assertTrue(storedGrants.isEmpty())
    }

    @Test
    fun `activating a module runs its activation hook and records the grant`() {
        moduleGrantService.activateOrganizationModule(organizationId, Module.ACCOUNTING)

        assertEquals(listOf(Module.ACCOUNTING), activations)
        assertEquals(setOf(Module.ACCOUNTING), heldAtOrganization())
        assertEquals(userId, storedGrants.single().createdById)
    }

    @Test
    fun `activating a module that is already active is rejected`() {
        moduleGrantService.activateOrganizationModule(organizationId, Module.ACCOUNTING)

        assertThrows(ModuleRuleException::class.java) {
            moduleGrantService.activateOrganizationModule(organizationId, Module.ACCOUNTING)
        }
    }

    @Test
    fun `a locked module cannot be deactivated`() {
        moduleGrantService.activateOrganizationModule(organizationId, Module.ACCOUNTING)

        val exception = assertThrows(ModuleRuleException::class.java) {
            moduleGrantService.deactivateOrganizationModule(organizationId, Module.ACCOUNTING)
        }

        assertEquals("Accounting cannot be deactivated", exception.message)
    }

    @Test
    fun `a module that another active module requires cannot be deactivated`() {
        moduleGrantService.grantOrganizationDefaults(organizationId, SignupTemplate.RETAIL_SHOP.defaultModules)
        moduleGrantService.activateLocationModule(organizationId, locationId, Module.SALES, setOf(Module.SALES))

        val exception = assertThrows(ModuleRuleException::class.java) {
            moduleGrantService.deactivateOrganizationModule(organizationId, Module.INVENTORY_MANAGEMENT)
        }

        assertEquals("Required by Barcode Scanning, Sales", exception.message)
    }

    @Test
    fun `a guarded module is checked by its lifecycle before it is deactivated`() {
        moduleGrantService.grantOrganizationDefaults(organizationId, setOf(Module.ACCOUNTING, Module.TAXES))
        taxesRemovable = false

        val exception = assertThrows(ModuleRuleException::class.java) {
            moduleGrantService.deactivateOrganizationModule(organizationId, Module.TAXES)
        }

        assertEquals(TAXES_STILL_ACTIVE, exception.message)
        assertTrue(Module.TAXES in heldAtOrganization())
    }

    @Test
    fun `deactivation stamps the grant instead of deleting it, and the module can be activated again`() {
        moduleGrantService.grantOrganizationDefaults(organizationId, setOf(Module.ACCOUNTING, Module.TAXES))

        moduleGrantService.deactivateOrganizationModule(organizationId, Module.TAXES)

        assertFalse(Module.TAXES in heldAtOrganization())
        val revoked = storedGrants.single { it.module == Module.TAXES }
        assertNotNull(revoked.revokedAt)
        assertEquals(userId, revoked.revokedBy)

        moduleGrantService.activateOrganizationModule(organizationId, Module.TAXES)

        assertTrue(Module.TAXES in heldAtOrganization())
        assertEquals(2, storedGrants.count { it.module == Module.TAXES })
    }

    @Test
    fun `a location module outside the location type allowance is rejected`() {
        moduleGrantService.grantOrganizationDefaults(organizationId, SignupTemplate.RETAIL_SHOP.defaultModules)

        assertThrows(ModuleRuleException::class.java) {
            moduleGrantService.activateLocationModule(organizationId, locationId, Module.SALES, emptySet())
        }
    }

    @Test
    fun `location defaults outside the location type allowance are rejected`() {
        val exception = assertThrows(ModuleRuleException::class.java) {
            moduleGrantService.grantLocationDefaults(organizationId, locationId, setOf(Module.SALES), emptySet())
        }

        assertEquals("Sales cannot be activated for this type of location", exception.message)
        assertTrue(storedGrants.isEmpty())
    }

    @Test
    fun `location defaults inside the allowance are granted`() {
        moduleGrantService.grantOrganizationDefaults(organizationId, SignupTemplate.RETAIL_SHOP.defaultModules)

        moduleGrantService.grantLocationDefaults(organizationId, locationId, setOf(Module.SALES), setOf(Module.SALES))

        assertEquals(setOf(Module.SALES), moduleResolver.locationModules(organizationId, locationId))
    }

    @Test
    fun `organization defaults reject a location module`() {
        assertThrows(ModuleRuleException::class.java) {
            moduleGrantService.grantOrganizationDefaults(organizationId, setOf(Module.SALES))
        }
    }

    @Test
    fun `a location module cannot be activated through the organization route`() {
        assertThrows(ModuleRuleException::class.java) {
            moduleGrantService.activateOrganizationModule(organizationId, Module.SALES)
        }
    }

    @Test
    fun `deactivating a module that is not held is rejected`() {
        val exception = assertThrows(ModuleRuleException::class.java) {
            moduleGrantService.deactivateOrganizationModule(organizationId, Module.TAXES)
        }

        assertEquals("Taxes is not active", exception.message)
    }

    @Test
    fun `a signup template records itself and grants its modules, seeding accounting first`() {
        moduleGrantService.applySignupTemplate(organizationId, SignupTemplate.RETAIL_SHOP)

        assertEquals(
            setOf(Module.ACCOUNTING, Module.INVENTORY_MANAGEMENT, Module.BARCODE_SCANNING),
            heldAtOrganization()
        )
        assertEquals(listOf(Module.ACCOUNTING), activations)
        verify(signupTemplateRepository).save(any())
    }

    @Test
    fun `no template grants accounting alone and records no template`() {
        moduleGrantService.applySignupTemplate(organizationId, null)

        assertEquals(setOf(Module.ACCOUNTING), heldAtOrganization())
        assertNull(storedGrants.single().locationId)
        verifyNoInteractions(signupTemplateRepository)
    }

    @Test
    fun `the deactivation check reports the reason without writing`() {
        moduleGrantService.grantOrganizationDefaults(organizationId, setOf(Module.ACCOUNTING, Module.TAXES))
        taxesRemovable = false
        val grantsBefore = storedGrants.size

        val reason = moduleGrantService.blockedDeactivationReason(organizationId, null, Module.TAXES)

        assertEquals(TAXES_STILL_ACTIVE, reason)
        assertEquals(grantsBefore, storedGrants.size)
    }

    private companion object {
        const val TAXES_STILL_ACTIVE = "Taxes cannot be deactivated while tax types are active"
    }
}
