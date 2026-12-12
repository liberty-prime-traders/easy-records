package app.myliberty.easy_records.locations.rest.endpoints.retail

import app.myliberty.easy_records.cross_tier.core.module.Module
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
) {

  @PostMapping
  fun start(@RequestBody sessionStartDto: PurchaseSessionStartDto): PurchaseSessionResponseDto =
    purchaseSessionHandler.start(sessionStartDto)

  @GetMapping("unsaved")
  fun listOpenSessions(
    @RequestParam(required = false, defaultValue = "false") mineOnly: Boolean
  ): List<PurchaseSessionSummaryDto> =
    purchaseSessionHandler.getSessionsForUnsavedPurchases(mineOnly)

  @GetMapping("{sessionId}")
  fun acquireSession(@PathVariable sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionHandler.acquireSession(sessionId)

  @PutMapping("{sessionId}/header")
  fun updateHeader(
    @PathVariable sessionId: UUID,
    @RequestBody headerUpdateDto: PurchaseSessionHeaderUpdateDto,
  ): PurchaseSessionResponseDto =
    purchaseSessionHeaderHandler.update(sessionId, headerUpdateDto)

  @PutMapping("{sessionId}/lines")
  fun applyLineChanges(
    @PathVariable sessionId: UUID,
    @RequestBody lineRequestDto: PurchaseSessionLineRequestDto,
  ): PurchaseSessionResponseDto =
    purchaseSessionLineHandler.applyLineChanges(sessionId, lineRequestDto)

  @PostMapping("{sessionId}/draft")
  fun saveDraft(@PathVariable sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionDraftSaver.saveDraft(sessionId)

  @PostMapping("{sessionId}/order")
  fun placeOrder(@PathVariable sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionOrderPlacer.placeOrder(sessionId)

  @DeleteMapping("unsaved/{sessionId}")
  fun abandon(@PathVariable sessionId: UUID): ResponseEntity<Unit> {
    purchaseSessionHandler.abandon(sessionId)
    return ResponseEntity.ok().build()
  }
}
