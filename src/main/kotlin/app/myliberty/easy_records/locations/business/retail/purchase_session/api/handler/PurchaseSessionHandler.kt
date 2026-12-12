package app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionAssembler
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLoader
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLock
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionStartDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionSummaryDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PurchaseSessionHandler(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionLoader: PurchaseSessionLoader,
  private val purchaseSessionAssembler: PurchaseSessionAssembler,
  private val purchaseSessionUpdateFinalizer: PurchaseSessionUpdateFinalizer,
  private val purchaseSessionLock: PurchaseSessionLock,
) {

  fun start(sessionStartDto: PurchaseSessionStartDto): PurchaseSessionResponseDto {
    val purchaseId = sessionStartDto.purchaseId
    if (purchaseId != null) {
      return purchaseSessionLock.withLock(purchaseId) {
        val existingSession = purchaseSessionStore.findOpenSessionForPurchase(purchaseId)
        if (existingSession != null) {
          return@withLock visit(existingSession)
        }
        purchaseSessionUpdateFinalizer.finalize(
          purchaseSessionLoader.loadFromDraft(UUID.randomUUID(), purchaseId)
        )
      }
    }
    val supplierId = sessionStartDto.supplierId!!
    return purchaseSessionUpdateFinalizer.finalize(
      purchaseSessionLoader.newSession(UUID.randomUUID(), supplierId)
    )
  }

  fun acquireSession(sessionId: UUID): PurchaseSessionResponseDto =
    visit(purchaseSessionStore.load(sessionId))

  fun getSessionsForUnsavedPurchases(mineOnly: Boolean): List<PurchaseSessionSummaryDto> {
    val userId = SessionContextProvider.getUserId()
    return purchaseSessionStore.listOpenSessions()
      .filter { session -> session.purchaseId == null && (!mineOnly || session.createdById == userId) }
      .let { sessions -> purchaseSessionAssembler.buildSummaries(sessions) }
  }

  fun abandon(sessionId: UUID) {
    purchaseSessionStore.delete(sessionId)
  }

  private fun visit(session: PurchaseSession): PurchaseSessionResponseDto {
    val visitedSession = session.markVisited(SessionContextProvider.getUserId())
    purchaseSessionStore.save(visitedSession)
    return purchaseSessionAssembler.buildResponse(visitedSession)
  }
}
