package app.myliberty.easy_records.locations.business.retail.sale_session.api.dto

import com.fasterxml.jackson.annotation.JsonProperty
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentDirection
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.business.Percentage
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity

data class SaleSessionStartDto(
    val contactId: UUID? = null,
    val saleId: UUID? = null,
    val copyFromSaleId: UUID? = null,
) {
    init {
        val nothingProvided = contactId == null && saleId == null && copyFromSaleId == null
        if (nothingProvided) {
            throw SaleFailure(SaleFailureCode.Session.START_WITHOUT_SOURCE, 
                "Either contactId, saleId or copyFromSaleId must be provided when starting a new Sale Session"
            )
        }
        val editAndCopyRequested = saleId != null && copyFromSaleId != null
        if (editAndCopyRequested) {
            throw SaleFailure(
                SaleFailureCode.Session.EDIT_AND_COPY,
                "A Sale Session cannot both edit a sale and copy from a sale"
            )
        }
    }
}

data class SaleSessionLineAddDto(
    val locationProductId: UUID,
    @param:JsonProperty("quantity")
    val userProvidedQuantity: PositiveUserProvidedQuantity,
)

data class SaleSessionLineUpdateDto(
    val identity: SessionIdentity,
    @param:JsonProperty("quantity")
    val userProvidedQuantity: PositiveUserProvidedQuantity,
    val unitId: UUID,
    val unitPriceOverride: Money? = null,
)

data class SaleSessionLineRequestDto(
    val additions: List<SaleSessionLineAddDto> = emptyList(),
    val updates: List<SaleSessionLineUpdateDto> = emptyList(),
    val removals: List<SessionIdentity> = emptyList(),
    val barcodesToAddOrIncrement: List<String> = emptyList(),
    val scanBatchId: UUID? = null,
)

data class SaleSessionRowIdentityDto(
    val identity: SessionIdentity,
)

data class SaleSessionAdjustmentAddDto(
    val relatedSaleLineIdentity: SessionIdentity? = null,
    val adjustmentReasonId: UUID,
    val direction: AdjustmentDirection,
    val percentage: Percentage,
    val note: String? = null,
    val approvedById: UUID? = null,
) {
    init {
        if (direction == AdjustmentDirection.BOTH) {
            throw SaleFailure(
                SaleFailureCode.Adjustment.BOTH_DIRECTIONS,
                "An adjustment is applied as a DISCOUNT or a SURCHARGE, never BOTH"
            )
        }
    }
}

data class SaleSessionPaymentAddDto(
    val paymentMethodId: UUID,
    val amount: PositiveMoney,
    val reference: String? = null,
    val paymentDate: OffsetDateTime? = null,
)

data class SaleSessionPaymentRemoveDto(
    val identity: SessionIdentity,
    val voidReason: String? = null,
)

data class SaleSessionHeaderUpdateDto(
    val contactId: Optional<UUID>? = null,
    val soldById: Optional<UUID>? = null,
    val dateSold: Optional<OffsetDateTime>? = null,
    val notes: Optional<String>? = null,
)

data class SaleSessionVoidDto(
    val reason: String,
)
