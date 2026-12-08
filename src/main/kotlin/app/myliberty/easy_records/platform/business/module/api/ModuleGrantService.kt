package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cross_tier.core.module.ModuleScope
import app.myliberty.easy_records.cross_tier.core.module.RemovalPolicy
import app.myliberty.easy_records.cross_tier.core.module.SignupTemplate
import app.myliberty.easy_records.platform.business.module.ModuleGrantEntity
import app.myliberty.easy_records.platform.business.module.ModuleGrantMapper
import app.myliberty.easy_records.platform.business.module.ModuleGrantRepository
import app.myliberty.easy_records.platform.business.module.OrganizationSignupTemplateEntity
import app.myliberty.easy_records.platform.business.module.OrganizationSignupTemplateRepository
import app.myliberty.easy_records.util.business.DateTimes
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.util.UUID

@Service
@TransactionalOnPlatformSchema
class ModuleGrantService(
    private val moduleGrantRepository: ModuleGrantRepository,
    private val moduleGrantMapper: ModuleGrantMapper,
    private val moduleResolver: ModuleResolver,
    private val organizationSignupTemplateRepository: OrganizationSignupTemplateRepository,
    moduleLifecycles: List<ModuleLifecycle>,
) {

    private val moduleLifecycleByModule: Map<Module, ModuleLifecycle> = moduleLifecycles.associateBy { it.module }

    fun applySignupTemplate(organizationId: UUID, signupTemplate: SignupTemplate?) {
        if (signupTemplate != null) {
            val templateEntity = OrganizationSignupTemplateEntity(organizationId, signupTemplate).apply {
                createdOn = DateTimes.Offset.Now.system()
                createdById = SessionContextProvider.getUserId()
            }
            organizationSignupTemplateRepository.save(templateEntity)
        }
        val defaultModules = signupTemplate?.defaultModules ?: setOf(Module.ACCOUNTING)
        grantOrganizationDefaults(organizationId, defaultModules)
    }

    fun grantOrganizationDefaults(organizationId: UUID, modules: Collection<Module>) {
        modules.forEach { requireScope(it, ModuleScope.ORGANIZATION) }
        grantDefaults(organizationId, null, modules)
    }

    fun grantLocationDefaults(
        organizationId: UUID,
        locationId: UUID,
        modules: Collection<Module>,
        allowedModules: Set<Module>,
    ) {
        modules.forEach {
            requireScope(it, ModuleScope.LOCATION)
            requireAllowed(it, allowedModules)
        }
        grantDefaults(organizationId, locationId, modules)
    }

    /** Declaration order, so a module's requirements are seeded before it. */
    private fun grantDefaults(organizationId: UUID, locationId: UUID?, modules: Collection<Module>) {
        val heldModules = grantedModules(organizationId, locationId)
        modules.filter { it !in heldModules }.sortedBy { it.ordinal }.forEach { module ->
            moduleLifecycleByModule[module]?.onActivate()
            insertGrant(organizationId, locationId, module)
        }
        evictAfterCommit(organizationId)
    }

    fun activateOrganizationModule(organizationId: UUID, module: Module) {
        requireScope(module, ModuleScope.ORGANIZATION)
        activate(organizationId, null, module)
    }

    fun activateLocationModule(organizationId: UUID, locationId: UUID, module: Module, allowedModules: Set<Module>) {
        requireScope(module, ModuleScope.LOCATION)
        requireAllowed(module, allowedModules)
        activate(organizationId, locationId, module)
    }

    fun deactivateOrganizationModule(organizationId: UUID, module: Module) {
        requireScope(module, ModuleScope.ORGANIZATION)
        deactivate(organizationId, null, module)
    }

    fun deactivateLocationModule(organizationId: UUID, locationId: UUID, module: Module) {
        requireScope(module, ModuleScope.LOCATION)
        deactivate(organizationId, locationId, module)
    }

    fun blockedActivationReason(organizationId: UUID, locationId: UUID?, module: Module): String? {
        if (module in grantedModules(organizationId, locationId)) return ALREADY_ACTIVE.format(module.label)
        val heldOrganizationModules = moduleResolver.organizationModules(organizationId)
        val missingModules = module.requires.filter { it !in heldOrganizationModules }
        if (missingModules.isNotEmpty()) return REQUIRES.format(missingModules.joinToString { it.label })
        return null
    }

    fun blockedDeactivationReason(organizationId: UUID, locationId: UUID?, module: Module): String? {
        if (module !in grantedModules(organizationId, locationId)) return NOT_ACTIVE.format(module.label)
        if (module.removal == RemovalPolicy.LOCKED) return CANNOT_BE_DEACTIVATED.format(module.label)
        val dependentModules = activeDependents(organizationId, module)
        if (dependentModules.isNotEmpty()) return REQUIRED_BY.format(dependentModules.joinToString { it.label })
        if (module.removal == RemovalPolicy.GUARDED) return removalCheckFailure(module)
        return null
    }

    fun history(organizationId: UUID): List<ModuleGrant> =
        moduleGrantRepository.findByOrganizationIdOrderByCreatedOnDesc(organizationId)
            .map { moduleGrantMapper.toDomainDto(it) }

    private fun activate(organizationId: UUID, locationId: UUID?, module: Module) {
        blockedActivationReason(organizationId, locationId, module)?.let { throw ModuleRuleException(it) }
        moduleLifecycleByModule[module]?.onActivate()
        insertGrant(organizationId, locationId, module)
        evictAfterCommit(organizationId)
    }

    private fun deactivate(organizationId: UUID, locationId: UUID?, module: Module) {
        blockedDeactivationReason(organizationId, locationId, module)?.let { throw ModuleRuleException(it) }
        val activeGrants = moduleGrantRepository.findByOrganizationIdAndRevokedAtIsNull(organizationId)
        activeGrants.filter { it.module == module && it.locationId == locationId }.forEach {
            it.revokedAt = DateTimes.Offset.Now.system()
            it.revokedBy = SessionContextProvider.getUserId()
        }
        evictAfterCommit(organizationId)
    }

    private fun removalCheckFailure(module: Module): String? {
        val failure = runCatching { moduleLifecycleByModule[module]?.checkRemovable() }.exceptionOrNull() ?: return null
        return failure.message ?: CANNOT_BE_DEACTIVATED.format(module.label)
    }

    private fun activeDependents(organizationId: UUID, module: Module): List<Module> =
        moduleResolver.grantsOf(organizationId).map { it.module }.filter { module in it.requires }.distinct().sorted()

    private fun grantedModules(organizationId: UUID, locationId: UUID?): Set<Module> =
        if (locationId == null) moduleResolver.organizationModules(organizationId)
        else moduleResolver.locationModules(organizationId, locationId)

    private fun requireScope(module: Module, scope: ModuleScope) {
        if (module.scope != scope) throw ModuleRuleException(WRONG_SCOPE.format(module.label, scope.name.lowercase()))
    }

    private fun requireAllowed(module: Module, allowedModules: Set<Module>) {
        if (module !in allowedModules) throw ModuleRuleException(NOT_ALLOWED_FOR_LOCATION_TYPE.format(module.label))
    }

    private fun insertGrant(organizationId: UUID, locationId: UUID?, module: Module) {
        val moduleGrantEntity = ModuleGrantEntity(organizationId, locationId, module).apply {
            createdOn = DateTimes.Offset.Now.system()
            createdById = SessionContextProvider.getUserId()
        }
        moduleGrantRepository.save(moduleGrantEntity)
    }

    private fun evictAfterCommit(organizationId: UUID) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            moduleResolver.evict(organizationId)
            return
        }
        TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
            override fun afterCommit() = moduleResolver.evict(organizationId)
        })
    }

    private companion object {
        const val ALREADY_ACTIVE = "%s is already active"
        const val NOT_ACTIVE = "%s is not active"
        const val CANNOT_BE_DEACTIVATED = "%s cannot be deactivated"
        const val REQUIRES = "Requires %s"
        const val REQUIRED_BY = "Required by %s"
        const val WRONG_SCOPE = "%s does not belong at the %s level"
        const val NOT_ALLOWED_FOR_LOCATION_TYPE = "%s cannot be activated for this type of location"
    }
}
