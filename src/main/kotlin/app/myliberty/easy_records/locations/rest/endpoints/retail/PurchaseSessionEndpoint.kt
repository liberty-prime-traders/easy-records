package app.myliberty.easy_records.locations.rest.endpoints.retail

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityEntry
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.RecordsPurchaseActivity
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.PurchaseSessionActivityReader
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit.PurchaseSessionDraftSaver
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit.PurchaseSessionOrderPlacer
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionHeaderUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionStartDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionSummaryDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler.PurchaseSessionHandler
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler.PurchaseSessionHeaderHandler
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler.PurchaseSessionLineHandler
import app.myliberty.easy_records.util.annotations.RequiresModule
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

@RequiresModule(Module.INVENTORY_MANAGEMENT)
@RestController
@RequestMapping("secured/purchase-sessions")
class PurchaseSessionEndpoint(
  private val purchaseSessionHandler: PurchaseSessionHandler,
  private val purchaseSessionHeaderHandler: PurchaseSessionHeaderHandler,
  private val purchaseSessionLineHandler: PurchaseSessionLineHandler,
  private val purchaseSessionDraftSaver: PurchaseSessionDraftSaver,
  private val purchaseSessionOrderPlacer: PurchaseSessionOrderPlacer,
  private val purchaseSessionActivityReader: PurchaseSessionActivityReader,
) {

  @RecordsPurchaseActivity(PurchaseActivityAction.PURCHASE_STARTED)
  @PostMapping
  fun start(@RequestBody purchaseSessionStartDto: PurchaseSessionStartDto): PurchaseSessionResponseDto =
    purchaseSessionHandler.start(purchaseSessionStartDto)

  @GetMapping("unsaved")
  fun listOpenSessions(
    @RequestParam(required = false, defaultValue = "false") mineOnly: Boolean
  ): List<PurchaseSessionSummaryDto> =
    purchaseSessionHandler.getSessionsForUnsavedPurchases(mineOnly)

  @RecordsPurchaseActivity(PurchaseActivityAction.PURCHASE_OPENED)
  @GetMapping("{sessionId}")
  fun acquireSession(@PathVariable sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionHandler.acquireSession(sessionId)

  @GetMapping("{sessionId}/activity")
  fun activity(
    @PathVariable sessionId: UUID,
    @RequestParam(defaultValue = "200") limit: Int,
  ): List<PurchaseActivityEntry> =
    purchaseSessionActivityReader.activityFor(sessionId, limit)

  @RecordsPurchaseActivity(PurchaseActivityAction.HEADER_UPDATED)
  @PutMapping("{sessionId}/header")
  fun updateHeader(
    @PathVariable sessionId: UUID,
    @RequestBody purchaseSessionHeaderUpdateDto: PurchaseSessionHeaderUpdateDto,
  ): PurchaseSessionResponseDto =
    purchaseSessionHeaderHandler.update(sessionId, purchaseSessionHeaderUpdateDto)

  @RecordsPurchaseActivity(PurchaseActivityAction.LINE_UPDATED)
  @PutMapping("{sessionId}/lines")
  fun applyLineChanges(
    @PathVariable sessionId: UUID,
    @RequestBody purchaseSessionLineRequestDto: PurchaseSessionLineRequestDto,
  ): PurchaseSessionResponseDto =
    purchaseSessionLineHandler.applyLineChanges(sessionId, purchaseSessionLineRequestDto)

  @RecordsPurchaseActivity(PurchaseActivityAction.DRAFT_SAVED)
  @PostMapping("{sessionId}/draft")
  fun saveDraft(@PathVariable sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionDraftSaver.saveDraft(sessionId)

  @RecordsPurchaseActivity(PurchaseActivityAction.PURCHASE_ORDERED)
  @PostMapping("{sessionId}/order")
  fun placeOrder(@PathVariable sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionOrderPlacer.placeOrder(sessionId)

  @RecordsPurchaseActivity(PurchaseActivityAction.SESSION_ABANDONED)
  @DeleteMapping("unsaved/{sessionId}")
  fun abandon(@PathVariable sessionId: UUID): ResponseEntity<Unit> {
    purchaseSessionHandler.abandon(sessionId)
    return ResponseEntity.ok().build()
  }
}
