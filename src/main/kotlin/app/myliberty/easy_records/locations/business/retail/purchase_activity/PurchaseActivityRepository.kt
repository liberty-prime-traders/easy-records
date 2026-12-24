package app.myliberty.easy_records.locations.business.retail.purchase_activity

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityOutcome
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface PurchaseActivityRepository : JpaRepository<PurchaseActivityEntity, UUID> {

  @Modifying
  @Query(
    "update PurchaseActivityEntity activity set activity.purchaseId = :purchaseId " +
      "where activity.sessionId = :sessionId and activity.purchaseId is null"
  )
  fun attachPurchaseToSessionRows(@Param("purchaseId") purchaseId: UUID, @Param("sessionId") sessionId: UUID): Int

  @Query(
    "select activity from PurchaseActivityEntity activity " +
      "where (activity.sessionId = :sessionId " +
        "and (:purchaseId is null or activity.purchaseId is null or activity.purchaseId = :purchaseId)) " +
        "or activity.purchaseId = :purchaseId " +
      "order by activity.createdOn desc, activity.referenceNumber desc"
  )
  fun findActivityFor(
    @Param("sessionId") sessionId: UUID,
    @Param("purchaseId") purchaseId: UUID?,
    pageable: Pageable,
  ): List<PurchaseActivityEntity>

  @Query(
    "select distinct activity.purchaseId from PurchaseActivityEntity activity " +
      "where activity.sessionId = :sessionId and activity.action = :action " +
      "and activity.outcome = :outcome and activity.purchaseId is not null"
  )
  fun findSavedPurchaseIds(
    sessionId: UUID,
    action: PurchaseActivityAction,
    outcome: PurchaseActivityOutcome,
  ): List<UUID>

  @Query(value = "select nextval('seq_purchase_activity_session_ref')", nativeQuery = true)
  fun nextSessionRef(): Long
}
