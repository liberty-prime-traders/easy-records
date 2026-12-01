package app.myliberty.easy_records.locations.rest.endpoints.retail

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.RecordsSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityEntry
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleConsolidationHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleConsolidationRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionAdjustmentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionActivityReader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionAdjustmentHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionHeaderHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionHeaderUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionLineHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionPaymentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionPaymentHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionPaymentRemoveDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionPersister
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionRowIdentityDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionStartDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionSummaryDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionVoidDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationCapability
import app.myliberty.easy_records.util.annotations.RequiresLocationCapability
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequiresLocationCapability(LocationCapability.SELLING)
@RequestMapping("secured/sale-sessions")
class SaleSessionEndpoint(
    private val saleSessionHandler: SaleSessionHandler,
    private val saleSessionHeaderHandler: SaleSessionHeaderHandler,
    private val saleSessionLineHandler: SaleSessionLineHandler,
    private val saleSessionAdjustmentHandler: SaleSessionAdjustmentHandler,
    private val saleSessionPaymentHandler: SaleSessionPaymentHandler,
    private val saleSessionPersister: SaleSessionPersister,
    private val saleConsolidationHandler: SaleConsolidationHandler,
    private val saleSessionActivityReader: SaleSessionActivityReader,
) {

    @PostMapping
    fun start(@RequestBody sessionStartDto: SaleSessionStartDto): SaleSessionResponseDto =
        saleSessionHandler.start(sessionStartDto)

    @PostMapping("consolidate")
    fun consolidateSales(
        @RequestBody saleConsolidationRequestDto: SaleConsolidationRequestDto
    ): SaleSessionResponseDto = saleConsolidationHandler.consolidate(saleConsolidationRequestDto)

    @PostMapping("{sessionId}/generate-consolidated-sale")
    fun generateConsolidatedSale(@PathVariable sessionId: UUID): SaleSessionResponseDto =
        saleConsolidationHandler.generate(sessionId)

    @GetMapping("unsaved")
    fun listOpenSessions(
        @RequestParam(required = false, defaultValue = "false") mineOnly: Boolean
    ): List<SaleSessionSummaryDto> = saleSessionHandler.getSessionsForUnsavedSales(mineOnly)

    @GetMapping("{sessionId}")
    fun acquireSession(@PathVariable sessionId: UUID): SaleSessionResponseDto =
        saleSessionHandler.acquireSession(sessionId)

    @GetMapping("{sessionId}/activity")
    fun activity(@PathVariable sessionId: UUID): List<SaleActivityEntry> =
        saleSessionActivityReader.activityFor(sessionId)

    @RecordsSaleActivity(SaleActivityAction.SESSION_ABANDONED)
    @DeleteMapping("unsaved/{sessionId}")
    fun abandon(@PathVariable sessionId: UUID): ResponseEntity<Unit> {
        saleSessionHandler.abandon(sessionId)
        return ResponseEntity.ok().build()
    }

    @RecordsSaleActivity(SaleActivityAction.LINE_QUANTITY_CHANGED)
    @PutMapping("{sessionId}/lines")
    fun applyLineChanges(
        @PathVariable sessionId: UUID,
        @RequestBody lineRequestDto: SaleSessionLineRequestDto,
    ): SaleSessionResponseDto = saleSessionLineHandler.applyLineChanges(sessionId, lineRequestDto)

    @RecordsSaleActivity(SaleActivityAction.LINE_RESTORED)
    @PostMapping("{sessionId}/lines/restore")
    fun restoreLine(
        @PathVariable sessionId: UUID,
        @RequestBody rowIdentityDto: SaleSessionRowIdentityDto,
    ): SaleSessionResponseDto = saleSessionLineHandler.restoreLine(sessionId, rowIdentityDto)

    @RecordsSaleActivity(SaleActivityAction.ADJUSTMENT_ADDED)
    @PostMapping("{sessionId}/adjustments")
    fun addAdjustment(
        @PathVariable sessionId: UUID,
        @RequestBody adjustmentAddDto: SaleSessionAdjustmentAddDto,
    ): SaleSessionResponseDto = saleSessionAdjustmentHandler.add(sessionId, adjustmentAddDto)

    @RecordsSaleActivity(SaleActivityAction.ADJUSTMENT_REMOVED)
    @DeleteMapping("{sessionId}/adjustments")
    fun removeAdjustment(
        @PathVariable sessionId: UUID,
        @RequestBody rowIdentityDto: SaleSessionRowIdentityDto,
    ): SaleSessionResponseDto = saleSessionAdjustmentHandler.remove(sessionId, rowIdentityDto)

    @RecordsSaleActivity(SaleActivityAction.PAYMENT_ADDED)
    @PostMapping("{sessionId}/payments")
    fun addPayment(
        @PathVariable sessionId: UUID,
        @RequestBody paymentAddDto: SaleSessionPaymentAddDto,
    ): SaleSessionResponseDto = saleSessionPaymentHandler.add(sessionId, paymentAddDto)

    @RecordsSaleActivity(SaleActivityAction.PAYMENT_REMOVED)
    @DeleteMapping("{sessionId}/payments")
    fun removePayment(
        @PathVariable sessionId: UUID,
        @RequestBody paymentRemoveDto: SaleSessionPaymentRemoveDto,
    ): SaleSessionResponseDto = saleSessionPaymentHandler.remove(sessionId, paymentRemoveDto)

    @RecordsSaleActivity(SaleActivityAction.CONTACT_CHANGED)
    @PutMapping("{sessionId}/header")
    fun updateHeader(
        @PathVariable sessionId: UUID,
        @RequestBody headerUpdateDto: SaleSessionHeaderUpdateDto,
    ): SaleSessionResponseDto = saleSessionHeaderHandler.update(sessionId, headerUpdateDto)

    @RecordsSaleActivity(SaleActivityAction.DRAFT_SAVED)
    @PostMapping("{sessionId}/draft")
    fun saveDraft(@PathVariable sessionId: UUID): SaleSessionResponseDto =
        saleSessionPersister.saveDraft(sessionId)

    @RecordsSaleActivity(SaleActivityAction.SALE_CONFIRMED)
    @PostMapping("{sessionId}/confirm")
    fun confirm(@PathVariable sessionId: UUID): SaleSessionResponseDto =
        saleSessionPersister.confirm(sessionId)

    @RecordsSaleActivity(SaleActivityAction.SALE_VOIDED)
    @PostMapping("{sessionId}/void")
    fun voidSale(
        @PathVariable sessionId: UUID,
        @RequestBody saleSessionVoidDto: SaleSessionVoidDto,
    ): SaleSessionResponseDto = saleSessionPersister.voidSale(sessionId, saleSessionVoidDto)
}
