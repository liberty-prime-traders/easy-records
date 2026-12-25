package app.myliberty.easy_records.locations.business.retail.purchase_activity

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityActionConverter
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityOutcome
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityOutcomeConverter
import app.myliberty.easy_records.util.annotations.HasReference
import app.myliberty.easy_records.util.model.ImmutableEntity
import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.model.TableNames
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Table
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.util.UUID

// purchase_id is set by a bulk update on first save; updatable = false keeps normal saves from writing it.
@Entity
@Table(name = TableNames.PURCHASE_ACTIVITY)
@HasReference(tableName = TableName.PURCHASE_ACTIVITY)
class PurchaseActivityEntity(

  @Column(name = "purchase_id", updatable = false)
  var purchaseId: UUID?,

  @Column(name = "session_id", nullable = false, updatable = false)
  var sessionId: UUID,

  @Column(name = "session_ref", nullable = false, updatable = false)
  var sessionRef: Long,

  @Convert(converter = PurchaseActivityActionConverter::class)
  @Column(name = "action", nullable = false, updatable = false, length = 5)
  var action: PurchaseActivityAction,

  @Convert(converter = PurchaseActivityOutcomeConverter::class)
  @Column(name = "outcome", nullable = false, updatable = false, length = 5)
  var outcome: PurchaseActivityOutcome,

  @Column(name = "failure_code", updatable = false, length = 5)
  var failureCode: String?,

  @Column(name = "failure_message", updatable = false)
  var failureMessage: String?,

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "details", updatable = false, columnDefinition = "jsonb")
  var details: Map<String, Any?>?,

) : ImmutableEntity()
