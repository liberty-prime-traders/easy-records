package app.myliberty.easy_records.locations.business.retail.sale_activity

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityOutcome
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

// sale_id is set by a bulk update, which skips ImmutableEntity's @PreUpdate guard; updatable = false keeps a normal save from writing it.
@Entity
@Table(name = TableNames.SALE_ACTIVITY)
@HasReference(tableName = TableName.SALE_ACTIVITY)
class SaleActivityEntity(

    @Column(name = "sale_id", updatable = false)
    var saleId: UUID?,

    @Column(name = "session_id", nullable = false, updatable = false)
    var sessionId: UUID,

    @Column(name = "session_ref", nullable = false, updatable = false)
    var sessionRef: Long,

    @Convert(converter = SaleActivityActionConverter::class)
    @Column(name = "action", nullable = false, updatable = false, length = 5)
    var action: SaleActivityAction,

    @Convert(converter = SaleActivityOutcomeConverter::class)
    @Column(name = "outcome", nullable = false, updatable = false, length = 5)
    var outcome: SaleActivityOutcome,

    @Column(name = "failure_code", updatable = false, length = 5)
    var failureCode: String?,

    @Column(name = "failure_message", updatable = false)
    var failureMessage: String?,

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details", updatable = false, columnDefinition = "jsonb")
    var details: Map<String, Any?>?,

) : ImmutableEntity()
