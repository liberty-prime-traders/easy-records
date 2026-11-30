package app.myliberty.easy_records.locations.business.retail.sale_activity

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetailEntry
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetailLayout
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactDto
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentReasonService
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueFetcher
import app.myliberty.easy_records.platform.business.sysuser.api.FullNames
import app.myliberty.easy_records.platform.business.sysuser.api.SysUserService
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class SaleActivityDetailsResolver(
    private val sysUserService: SysUserService,
    private val contactService: ContactService,
    private val unitValueFetcher: UnitValueFetcher,
    private val adjustmentReasonService: AdjustmentReasonService,
) {

    fun loadLabels(): SaleActivityLabels = SaleActivityLabels(
        userNamesById = sysUserService.getUsersById().mapValues { (_, sysUser) -> sysUser.fullName },
        contactNamesById = contactService.getContactsById().mapValues { (_, contactDto) -> displayName(contactDto) },
        unitNamesById = unitValueFetcher.getUnitNamesById(),
        adjustmentReasonNamesById = adjustmentReasonService.getReasonNamesById(),
    )

    fun resolve(
        saleActivityAction: SaleActivityAction,
        storedDetails: Map<String, Any?>?,
        saleActivityLabels: SaleActivityLabels,
    ): List<SaleActivityDetailEntry> {
        if (storedDetails == null) return emptyList()
        val knownDetails = storedDetails.entries
            .mapNotNull { (storedKey, value) -> SaleActivityDetail.fromKey(storedKey)?.let { it to value } }
            .toMap()
        val namedDetails = withAdjustmentReasonName(
            withChangeNames(saleActivityAction, knownDetails, saleActivityLabels),
            saleActivityLabels.adjustmentReasonNamesById,
        )
        val knownEntries = namedDetails.entries
            .sortedBy { (saleActivityDetail, _) -> saleActivityDetail.ordinal }
            .map { (saleActivityDetail, value) ->
                SaleActivityDetailEntry(saleActivityDetail.key, value, saleActivityDetail.layout)
            }
        val unknownEntries = storedDetails.entries
            .filter { (storedKey, _) -> SaleActivityDetail.fromKey(storedKey) == null }
            .sortedBy { (storedKey, _) -> storedKey }
            .map { (storedKey, value) -> SaleActivityDetailEntry(storedKey, value, SaleActivityDetailLayout.INLINE) }
        return knownEntries + unknownEntries
    }

    private fun withChangeNames(
        saleActivityAction: SaleActivityAction,
        details: Map<SaleActivityDetail, Any?>,
        saleActivityLabels: SaleActivityLabels,
    ): Map<SaleActivityDetail, Any?> = when (saleActivityAction) {
        SaleActivityAction.CONTACT_CHANGED -> details.mapChange(saleActivityLabels.contactNamesById)
        SaleActivityAction.SOLD_BY_CHANGED -> details.mapChange(saleActivityLabels.userNamesById)
        SaleActivityAction.LINE_UNIT_CHANGED -> details.mapChange(saleActivityLabels.unitNamesById)
        else -> details
    }

    private fun withAdjustmentReasonName(
        details: Map<SaleActivityDetail, Any?>,
        adjustmentReasonNamesById: Map<UUID, String>,
    ): Map<SaleActivityDetail, Any?> {
        val adjustmentReasonId = details[SaleActivityDetail.ADJUSTMENT_REASON_ID] as? String ?: return details
        val adjustmentReasonName = adjustmentReasonNamesById[UUID.fromString(adjustmentReasonId)]
        return details.filterKeys { it != SaleActivityDetail.ADJUSTMENT_REASON_ID } +
            (SaleActivityDetail.ADJUSTMENT_REASON to adjustmentReasonName)
    }

    private fun Map<SaleActivityDetail, Any?>.mapChange(namesById: Map<UUID, String>): Map<SaleActivityDetail, Any?> =
        mapValues { (saleActivityDetail, value) ->
            val isChangeDetail = saleActivityDetail in CHANGE_DETAILS
            if (isChangeDetail) (value as? String)?.let { namesById[UUID.fromString(it)] } ?: value else value
        }

    private fun displayName(contactDto: ContactDto): String =
        contactDto.companyName?.takeIf { it.isNotBlank() }
            ?: FullNames.of(contactDto.firstName.orEmpty(), contactDto.lastName)

    private companion object {
        val CHANGE_DETAILS = setOf(SaleActivityDetail.BEFORE, SaleActivityDetail.AFTER)
    }
}
