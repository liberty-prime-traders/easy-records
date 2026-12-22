package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.lock.api.OrgEntityAdvisoryLock
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeActiveGuard
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryEntity
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryRepository
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryValidator
import app.myliberty.easy_records.util.business.lock.LockNamespaces
import app.myliberty.easy_records.util.exceptions.DeletingNonExistingRecordException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema
class OrgTaxTypeDefaultCategoryService(
    private val orgTaxTypeDefaultCategoryRepository: OrgTaxTypeDefaultCategoryRepository,
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val orgJurisdictionTaxTypeActiveGuard: OrgJurisdictionTaxTypeActiveGuard,
    private val orgTaxTypeCategoryFetcher: OrgTaxTypeCategoryFetcher,
    private val orgTaxTypeDefaultCategoryFetcher: OrgTaxTypeDefaultCategoryFetcher,
    private val orgTaxTypeDefaultCategoryValidator: OrgTaxTypeDefaultCategoryValidator,
    private val orgEntityAdvisoryLock: OrgEntityAdvisoryLock
) {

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

    fun changeDefault(
        orgTaxTypeDefaultCategoryChangeDto: OrgTaxTypeDefaultCategoryChangeDto
    ): List<OrgTaxTypeDefaultCategoryResponseDto> {
        val orgJurisdictionTaxTypeId = orgTaxTypeDefaultCategoryChangeDto.orgJurisdictionTaxTypeId
        orgJurisdictionTaxTypeActiveGuard.requireActive(orgJurisdictionTaxTypeId)
        val orgJurisdictionTaxType = orgJurisdictionTaxTypeFetcher.getDto(orgJurisdictionTaxTypeId)
        orgEntityAdvisoryLock.acquire(LockNamespaces.ORG_TAX_TYPE_DEFAULT_CATEGORY, orgJurisdictionTaxTypeId.toString())
        orgTaxTypeDefaultCategoryValidator.validateChangeAfterLock(
            orgTaxTypeDefaultCategoryChangeDto,
            orgJurisdictionTaxType.jurisdictionTaxTypeId
        )

        val newOrgTaxTypeCategoryId = orgTaxTypeCategoryFetcher.requireOpenCategoryId(
            orgJurisdictionTaxTypeId,
            orgTaxTypeDefaultCategoryChangeDto.taxCategory
        )
        val currentDefault = orgTaxTypeDefaultCategoryRepository.findOpenDefault(orgJurisdictionTaxTypeId)
        if (currentDefault != null) {
            currentDefault.endDate = orgTaxTypeDefaultCategoryChangeDto.startDate.minusDays(1)
            // Hibernate flushes inserts before updates, so the old row must close first or the open-row unique index rejects the new one.
            orgTaxTypeDefaultCategoryRepository.saveAndFlush(currentDefault)
        }
        val newDefault = orgTaxTypeDefaultCategoryRepository.save(
            OrgTaxTypeDefaultCategoryEntity(
                orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
                orgTaxTypeCategoryId = newOrgTaxTypeCategoryId,
                startDate = orgTaxTypeDefaultCategoryChangeDto.startDate
            )
        )
        return orgTaxTypeDefaultCategoryFetcher.toResponseDtos(listOfNotNull(currentDefault, newDefault))
    }

    fun deleteFutureDefault(orgTaxTypeDefaultCategoryId: UUID): List<OrgTaxTypeDefaultCategoryResponseDto> {
        val orgJurisdictionTaxTypeId = orgTaxTypeDefaultCategoryRepository
            .findOrgJurisdictionTaxTypeIdById(orgTaxTypeDefaultCategoryId)
            ?: throw DeletingNonExistingRecordException()
        orgJurisdictionTaxTypeActiveGuard.requireActive(orgJurisdictionTaxTypeId)
        orgEntityAdvisoryLock.acquire(LockNamespaces.ORG_TAX_TYPE_DEFAULT_CATEGORY, orgJurisdictionTaxTypeId.toString())

        val timeline = orgTaxTypeDefaultCategoryRepository.findAllByOrgJurisdictionTaxTypeId(orgJurisdictionTaxTypeId)
        val futureDefault = timeline.firstOrNull { it.id == orgTaxTypeDefaultCategoryId }
            ?: throw DeletingNonExistingRecordException()
        orgTaxTypeDefaultCategoryValidator.validateDeletableAfterLock(futureDefault)

        val dayBeforeFutureStart = futureDefault.startDate.minusDays(1)
        val precedingDefault = timeline.firstOrNull { it.endDate == dayBeforeFutureStart }
        orgTaxTypeDefaultCategoryRepository.delete(futureDefault)
        // Hibernate flushes updates before deletes, so without this flush the open-row unique index sees two open rows.
        orgTaxTypeDefaultCategoryRepository.flush()
        if (precedingDefault != null) {
            precedingDefault.endDate = futureDefault.endDate
            orgTaxTypeDefaultCategoryRepository.saveAndFlush(precedingDefault)
        }
        return orgTaxTypeDefaultCategoryFetcher.toResponseDtos(listOfNotNull(precedingDefault))
    }
}
