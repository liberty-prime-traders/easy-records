package app.myliberty.easy_records.locations.business.retail.sale_payment_intent

import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentCancelReason
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentStatus
import app.myliberty.easy_records.util.annotations.HasReference
import app.myliberty.easy_records.util.model.HasReferenceEntity
import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.model.TableNames
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = TableNames.SALE_PAYMENT_INTENT)
@HasReference(tableName = TableName.SALE_PAYMENT_INTENT)
class SalePaymentIntentEntity(

    @Column(name = "sale_id", nullable = false, updatable = false)
    var saleId: UUID,

    @Column(name = "session_ref", nullable = false, updatable = false)
    var sessionRef: Long,

    @Column(name = "session_payment_key", nullable = false, updatable = false)
    var sessionPaymentKey: UUID,

    @Convert(converter = SalePaymentIntentStatusConverter::class)
    @Column(name = "status", nullable = false, length = 5)
    var status: SalePaymentIntentStatus,

    @Column(name = "amount", nullable = false, precision = 19, scale = 4, updatable = false)
    var amount: BigDecimal,

    @Column(name = "payment_method_id", nullable = false, updatable = false)
    var paymentMethodId: UUID,

    @Column(name = "reference", updatable = false)
    var reference: String?,

    @Column(name = "payment_date", updatable = false)
    var paymentDate: OffsetDateTime?,

    @Column(name = "sale_payment_id")
    var salePaymentId: UUID? = null,

    @Convert(converter = SalePaymentIntentCancelReasonConverter::class)
    @Column(name = "cancel_reason", length = 5)
    var cancelReason: SalePaymentIntentCancelReason? = null,

    @Column(name = "resolved_on")
    var resolvedOn: OffsetDateTime? = null,

    @Column(name = "resolved_by_id")
    var resolvedById: UUID? = null,

) : HasReferenceEntity()
