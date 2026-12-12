package app.myliberty.easy_records.platform.business.tax_type

import app.myliberty.easy_records.configuration.session.withOrganizationSession
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryService
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryMessages
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.organization.api.OrganizationService
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

// Organization data sits in separate schemas, so every organization is visited; this runs only when the supported set changes.
@Component
class TaxCategorySetPropagator(
    private val organizationService: OrganizationService,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val orgTaxTypeCategoryService: OrgTaxTypeCategoryService
) {

    private val logger = LoggerFactory.getLogger(TaxCategorySetPropagator::class.java)

    fun requireRemovable(taxTypeId: UUID, removedTaxCategories: Set<TaxCategory>) {
        if (removedTaxCategories.isEmpty()) return
        val jurisdictionTaxTypeIds = jurisdictionTaxTypeFetcher.getIdsByTaxTypeId(taxTypeId)
        if (jurisdictionTaxTypeIds.isEmpty()) return

        val blockingOrganizationsByTaxCategory = removedTaxCategories.associateWith { mutableListOf<TaxCategoryRemovalBlock.BlockingOrganization>() }
        organizationService.getAllOrganizationDtos().forEach { organization ->
            if (organization.schemaName == null) return@forEach
            val referencesByTaxCategory = withOrganizationSession(organization) {
                orgTaxTypeCategoryService.countCurrentOrFutureReferences(jurisdictionTaxTypeIds, removedTaxCategories)
            }
            referencesByTaxCategory.forEach { (taxCategory, references) ->
                blockingOrganizationsByTaxCategory.getValue(taxCategory).add(
                    TaxCategoryRemovalBlock.BlockingOrganization(
                        organizationId = organization.id,
                        organizationName = organization.name,
                        references = references
                    )
                )
            }
        }

        val removalBlocks = blockingOrganizationsByTaxCategory
            .filterValues { it.isNotEmpty() }
            .map { (taxCategory, blockingOrganizations) -> TaxCategoryRemovalBlock(taxCategory, blockingOrganizations) }
        if (removalBlocks.isEmpty()) return
        val message = TaxCategoryMessages.removalRefused(
            removalBlocks.associate { block ->
                block.taxCategory to block.organizations.map { it.organizationName to it.references }
            }
        )
        throw LibertyGenericException(message, payload = removalBlocks)
    }

    // A failing organization is logged and skipped: its admin data fix re-runs the sync, and ending rows is repeatable.
    fun propagate(taxTypeId: UUID, addedTaxCategories: Set<TaxCategory>, removedTaxCategories: Set<TaxCategory>) {
        if (addedTaxCategories.isEmpty() && removedTaxCategories.isEmpty()) return
        val jurisdictionTaxTypeIds = jurisdictionTaxTypeFetcher.getIdsByTaxTypeId(taxTypeId)
        if (jurisdictionTaxTypeIds.isEmpty()) return
        organizationService.getAllOrganizationDtos().forEach { organization ->
            if (organization.schemaName == null) return@forEach
            try {
                withOrganizationSession(organization) {
                    if (removedTaxCategories.isNotEmpty()) orgTaxTypeCategoryService.terminateOpenCategories(jurisdictionTaxTypeIds, removedTaxCategories)
                    if (addedTaxCategories.isNotEmpty()) orgTaxTypeCategoryService.createMissingCategories(jurisdictionTaxTypeIds, addedTaxCategories)
                }
            } catch (exception: Exception) {
                logger.error("Tax category set change not applied for organization {}; re-run its tax type defaults fix", organization.id, exception)
            }
        }
    }
}
