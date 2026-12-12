package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryService
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryEntity
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryMapper
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryRepository
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema
class OrgTaxTypeDefaultCategoryService(
    private val orgTaxTypeDefaultCategoryRepository: OrgTaxTypeDefaultCategoryRepository,
    private val orgTaxTypeDefaultCategoryMapper: OrgTaxTypeDefaultCategoryMapper,
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val orgTaxTypeCategoryFetcher: OrgTaxTypeCategoryFetcher,
    private val orgTaxTypeCategoryService: OrgTaxTypeCategoryService
) {

    fun resolveInitialTaxCategory(jurisdictionTaxTypeId: UUID, requestedTaxCategory: TaxCategory?): TaxCategory {
        if (requestedTaxCategory != null) {
            jurisdictionTaxTypeFetcher.requireSupportedTaxCategory(jurisdictionTaxTypeId, requestedTaxCategory)
            return requestedTaxCategory
        }
        val supportedTaxCategories = jurisdictionTaxTypeFetcher.getSupportedTaxCategories(jurisdictionTaxTypeId)
        return when {
            TaxCategory.STANDARD in supportedTaxCategories -> TaxCategory.STANDARD
            supportedTaxCategories.size == 1 -> supportedTaxCategories.single()
            else -> throw LibertyGenericException("Choose the default tax category")
        }
    }

    fun createInitialRows(initialDefaults: Collection<OrgTaxTypeInitialDefault>) {
        val initialRows = initialDefaults.map { initialDefault ->
            OrgTaxTypeDefaultCategoryEntity(
                orgJurisdictionTaxTypeId = initialDefault.orgJurisdictionTaxTypeId,
                orgTaxTypeCategoryId = orgTaxTypeCategoryFetcher.requireOpenCategoryId(
                    initialDefault.orgJurisdictionTaxTypeId,
                    initialDefault.taxCategory
                ),
                startDate = initialDefault.startDate
            )
        }
        orgTaxTypeDefaultCategoryRepository.saveAll(initialRows)
    }

    // Short-lived: deleted with the admin data fix once every organization has run it.
    fun backfillMissingDefaults() {
        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()
        val orgJurisdictionTaxTypeIdsWithDefault = orgTaxTypeDefaultCategoryRepository.findAll()
            .map { it.orgJurisdictionTaxTypeId }
            .toSet()
        val orgJurisdictionTaxTypesWithoutDefault = orgJurisdictionTaxTypeFetcher.getAllDtos()
            .filter { it.id !in orgJurisdictionTaxTypeIdsWithDefault }
            .filterNot { appliesToWholeTransaction(it.jurisdictionTaxTypeId) }
        createInitialRows(orgJurisdictionTaxTypesWithoutDefault.map { orgJurisdictionTaxType ->
            OrgTaxTypeInitialDefault(
                orgJurisdictionTaxTypeId = orgJurisdictionTaxType.id,
                taxCategory = resolveInitialTaxCategory(orgJurisdictionTaxType.jurisdictionTaxTypeId, null),
                startDate = DateTimes.Local.atOrganizationZone(orgJurisdictionTaxType.createdOn)
            )
        })
    }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findDefaultCategoryForDate(orgJurisdictionTaxTypeId: UUID, date: LocalDate): TaxCategory? =
        orgTaxTypeDefaultCategoryRepository.findCoveringDate(orgJurisdictionTaxTypeId, date)
            ?.let { orgTaxTypeCategoryFetcher.getTaxCategoryById().getValue(it.orgTaxTypeCategoryId) }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun getAll(): List<OrgTaxTypeDefaultCategoryResponseDto> {
        val orgJurisdictionTaxTypeIds = orgJurisdictionTaxTypeFetcher.getAllDtos().map { it.id }
        if (orgJurisdictionTaxTypeIds.isEmpty()) return emptyList()
        return newestFirst(orgTaxTypeDefaultCategoryRepository.findAllByOrgJurisdictionTaxTypeIdIn(orgJurisdictionTaxTypeIds))
    }

    private fun newestFirst(defaultCategories: List<OrgTaxTypeDefaultCategoryEntity>): List<OrgTaxTypeDefaultCategoryResponseDto> {
        val taxCategoryById = orgTaxTypeCategoryFetcher.getTaxCategoryById()
        val today = DateTimes.Local.Now.organization()
        val categoryIdsWithoutCurrentRate = orgTaxTypeCategoryService.findOpenCategoryIdsWithoutCurrentRate(today)
        return defaultCategories
            .sortedByDescending { it.startDate }
            .map {
                orgTaxTypeDefaultCategoryMapper.toResponseDto(
                    it,
                    taxCategoryById.getValue(it.orgTaxTypeCategoryId),
                    today,
                    it.orgTaxTypeCategoryId in categoryIdsWithoutCurrentRate
                )
            }
    }

    fun changeDefault(changeDto: OrgTaxTypeDefaultCategoryChangeDto): List<OrgTaxTypeDefaultCategoryResponseDto> {
        val orgJurisdictionTaxType = orgJurisdictionTaxTypeFetcher.getAllDtos()
            .firstOrNull { it.id == changeDto.orgJurisdictionTaxTypeId }
            ?: throw LibertyGenericException("Org jurisdiction tax type not found")
        if (appliesToWholeTransaction(orgJurisdictionTaxType.jurisdictionTaxTypeId)) {
            throw LibertyGenericException(
                "This tax type applies to the whole transaction, so it has no default tax category"
            )
        }
        jurisdictionTaxTypeFetcher.requireSupportedTaxCategory(
            orgJurisdictionTaxType.jurisdictionTaxTypeId,
            changeDto.taxCategory
        )
        if (changeDto.taxCategory !in orgTaxTypeCategoryService.offeredTaxCategories(changeDto.orgJurisdictionTaxTypeId))
            throw LibertyGenericException(
                "${changeDto.taxCategory.name} is not offered for this tax type; standard and reduced need a current or future rate first"
            )

        val history = orgTaxTypeDefaultCategoryRepository
            .findAllByOrgJurisdictionTaxTypeIdOrderByStartDateAsc(changeDto.orgJurisdictionTaxTypeId)
        val openRow = history.firstOrNull { it.endDate == null }
        val latestEndDate = history.mapNotNull { it.endDate }.maxOrNull()

        if (openRow != null && !changeDto.startDate.isAfter(openRow.startDate))
            throw LibertyGenericException("The new default must start after ${openRow.startDate}")
        if (latestEndDate != null && !changeDto.startDate.isAfter(latestEndDate))
            throw LibertyGenericException("The new default must start after $latestEndDate")

        openRow?.endDate = changeDto.startDate.minusDays(1)
        orgTaxTypeDefaultCategoryRepository.save(
            OrgTaxTypeDefaultCategoryEntity(
                orgJurisdictionTaxTypeId = changeDto.orgJurisdictionTaxTypeId,
                orgTaxTypeCategoryId = orgTaxTypeCategoryFetcher.requireOpenCategoryId(
                    changeDto.orgJurisdictionTaxTypeId,
                    changeDto.taxCategory
                ),
                startDate = changeDto.startDate
            )
        )
        return newestFirst(
            orgTaxTypeDefaultCategoryRepository.findAllByOrgJurisdictionTaxTypeIdOrderByStartDateAsc(changeDto.orgJurisdictionTaxTypeId)
        )
    }

    private fun appliesToWholeTransaction(jurisdictionTaxTypeId: UUID): Boolean =
        jurisdictionTaxTypeFetcher.getTaxApplicationLevel(jurisdictionTaxTypeId) == TaxApplicationLevel.TRANSACTION
}
