package app.myliberty.easy_records.locations.business.retail.sale_activity

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetailEntry
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetailLayout
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentReasonService
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueFetcher
import app.myliberty.easy_records.platform.business.sysuser.api.SysUserService
import app.myliberty.easy_records.platform.business.sysuser.api.SysUserWithProfileDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.UUID

class SaleActivityDetailsResolverTest {

    private val userId = UUID.randomUUID()
    private val unitValueId = UUID.randomUUID()
    private val adjustmentReasonId = UUID.randomUUID()
    private val sysUserService = mock(SysUserService::class.java)
    private val contactService = mock(ContactService::class.java)
    private val unitValueFetcher = mock(UnitValueFetcher::class.java)
    private val adjustmentReasonService = mock(AdjustmentReasonService::class.java)
    private val saleActivityDetailsResolver = SaleActivityDetailsResolver(
        sysUserService = sysUserService,
        contactService = contactService,
        unitValueFetcher = unitValueFetcher,
        adjustmentReasonService = adjustmentReasonService,
    )
    private val saleActivityLabels = SaleActivityLabels(
        userNamesById = mapOf(userId to "Ada Lovelace"),
        contactNamesById = emptyMap(),
        unitNamesById = mapOf(unitValueId to "Box"),
        adjustmentReasonNamesById = mapOf(adjustmentReasonId to "Damaged"),
    )

    @Test
    fun `labels are loaded once from each source`() {
        `when`(sysUserService.getUsersById())
            .thenReturn(mapOf(userId to SysUserWithProfileDto(userId, null, "Ada Lovelace", "AL", null)))
        `when`(contactService.getContactsById()).thenReturn(emptyMap())
        `when`(unitValueFetcher.getUnitNamesById()).thenReturn(mapOf(unitValueId to "Box"))
        `when`(adjustmentReasonService.getReasonNamesById()).thenReturn(mapOf(adjustmentReasonId to "Damaged"))

        assertEquals(saleActivityLabels, saleActivityDetailsResolver.loadLabels())
    }

    @Test
    fun `a sold by change shows the user names instead of their ids`() {
        val resolvedDetails = saleActivityDetailsResolver.resolve(
            SaleActivityAction.SOLD_BY_CHANGED,
            mapOf("before" to userId.toString(), "after" to null),
            saleActivityLabels,
        )

        assertEquals(listOf(inline("before", "Ada Lovelace"), inline("after", null)), resolvedDetails)
    }

    @Test
    fun `a unit change shows the unit names after the product`() {
        val resolvedDetails = saleActivityDetailsResolver.resolve(
            SaleActivityAction.LINE_UNIT_CHANGED,
            mapOf("after" to unitValueId.toString(), "before" to unitValueId.toString(), "product" to "LPRD1 - Sugar"),
            saleActivityLabels,
        )

        assertEquals(
            listOf(inline("product", "LPRD1 - Sugar"), inline("before", "Box"), inline("after", "Box")),
            resolvedDetails,
        )
    }

    @Test
    fun `an adjustment reason id becomes its name`() {
        val resolvedDetails = saleActivityDetailsResolver.resolve(
            SaleActivityAction.ADJUSTMENT_ADDED,
            mapOf("adjustmentReasonId" to adjustmentReasonId.toString(), "lineScoped" to true),
            saleActivityLabels,
        )

        assertEquals(listOf(inline("adjustmentReason", "Damaged"), inline("lineScoped", true)), resolvedDetails)
    }

    @Test
    fun `a long detail is laid out on its own line`() {
        val resolvedDetails = saleActivityDetailsResolver.resolve(
            SaleActivityAction.LINE_CONSOLIDATED,
            mapOf("distribution" to "1 Piece (SA1) + 2 Pieces (SA2) = 3 Pieces", "product" to "LPRD1 - Sugar"),
            saleActivityLabels,
        )

        assertEquals(
            listOf(
                inline("product", "LPRD1 - Sugar"),
                SaleActivityDetailEntry(
                    "distribution",
                    "1 Piece (SA1) + 2 Pieces (SA2) = 3 Pieces",
                    SaleActivityDetailLayout.BLOCK,
                ),
            ),
            resolvedDetails,
        )
    }

    @Test
    fun `a key no longer written is kept at the end inline instead of being dropped`() {
        val resolvedDetails = saleActivityDetailsResolver.resolve(
            SaleActivityAction.CONSOLIDATION_STARTED,
            mapOf("sourceSaleCount" to 2, "consolidating" to "SA1, SA2"),
            saleActivityLabels,
        )

        assertEquals(listOf(inline("consolidating", "SA1, SA2"), inline("sourceSaleCount", 2)), resolvedDetails)
    }

    @Test
    fun `absent details resolve to no entries`() {
        assertEquals(
            emptyList<SaleActivityDetailEntry>(),
            saleActivityDetailsResolver.resolve(SaleActivityAction.SALE_OPENED, null, saleActivityLabels),
        )
    }

    private fun inline(key: String, value: Any?) = SaleActivityDetailEntry(key, value, SaleActivityDetailLayout.INLINE)
}
