package app.myliberty.easy_records.locations.rest.endpoints.retail

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.RecordsSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityEntry
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleConsolidationHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleConsolidationRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionAdjustmentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionActivityReader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionAdjustmentHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionHeaderHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionHeaderUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionLineHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionPaymentHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentRemoveDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.commit.SaleSessionConfirmer
import app.myliberty.easy_records.locations.business.retail.sale_session.api.commit.SaleSessionDraftSaver
import app.myliberty.easy_records.locations.business.retail.sale_session.api.commit.SaleSessionVoider
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionRowIdentityDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionStartDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionSummaryDto
import app.myliberty.easy_records.util.annotations.FreezeStockWrites
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionVoidDto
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
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@FreezeStockWrites
@RequiresModule(Module.SALES)
@RestController
@RequestMapping("secured/sale-sessions")
class SaleSessionEndpoint(
    private val saleSessionHandler: SaleSessionHandler,
    private val saleSessionHeaderHandler: SaleSessionHeaderHandler,
    private val saleSessionLineHandler: SaleSessionLineHandler,
    private val saleSessionAdjustmentHandler: SaleSessionAdjustmentHandler,
    private val saleSessionPaymentHandler: SaleSessionPaymentHandler,
    private val saleSessionDraftSaver: SaleSessionDraftSaver,
    private val saleSessionConfirmer: SaleSessionConfirmer,
    private val saleSessionVoider: SaleSessionVoider,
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
        saleSessionDraftSaver.saveDraft(sessionId)

    @RecordsSaleActivity(SaleActivityAction.SALE_CONFIRMED)
    @PostMapping("{sessionId}/confirm")
    fun confirm(@PathVariable sessionId: UUID): SaleSessionResponseDto =
        saleSessionConfirmer.confirm(sessionId)

    @RecordsSaleActivity(SaleActivityAction.SALE_VOIDED)
    @PostMapping("{sessionId}/void")
    fun voidSale(
        @PathVariable sessionId: UUID,
        @RequestBody saleSessionVoidDto: SaleSessionVoidDto,
    ): SaleSessionResponseDto = saleSessionVoider.voidSale(sessionId, saleSessionVoidDto)
}
