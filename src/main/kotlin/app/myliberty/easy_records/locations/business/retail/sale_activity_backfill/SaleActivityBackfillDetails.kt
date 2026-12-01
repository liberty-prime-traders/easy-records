package app.myliberty.easy_records.locations.business.retail.sale_activity_backfill

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityBackfillEvent
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.changeDetails
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductSummaryDto
import app.myliberty.easy_records.util.business.DisplayFormatters
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

// Short-lived: deleted with the rest of the sale activity backfill once every organization has run it.
object SaleActivityBackfillDetails {

    // Same keys and renderings as the live recorders, so the history shows both alike; BACKFILLED tells them apart.
    fun forEvent(
        saleActivityBackfillEvent: SaleActivityBackfillEvent,
        productSummariesById: Map<UUID, LocationProductSummaryDto>,
        quantityBreakdownsByBaseUnitId: Map<UUID, QuantityBreakdown>,
        paymentMethodNamesById: Map<UUID, String>,
    ): Map<SaleActivityDetail, Any?> {
        val productSummary = saleActivityBackfillEvent.locationProductId?.let { productSummariesById.getValue(it) }
        val quantityBreakdown = productSummary?.let { quantityBreakdownsByBaseUnitId.getValue(it.baseUnitId) }
        val productDetail = productSummary?.let { mapOf(SaleActivityDetail.PRODUCT to it.printLabel) }.orEmpty()
        val actionDetails = when (saleActivityBackfillEvent.action) {
            SaleActivityAction.DATE_SOLD_CHANGED -> changeDetails(
                utcInstantText(saleActivityBackfillEvent.beforeValue),
                utcInstantText(saleActivityBackfillEvent.afterValue)
            )

            SaleActivityAction.CONTACT_CHANGED,
            SaleActivityAction.SOLD_BY_CHANGED,
            SaleActivityAction.NOTES_CHANGED ->
                changeDetails(saleActivityBackfillEvent.beforeValue, saleActivityBackfillEvent.afterValue)

            SaleActivityAction.SALE_VOIDED,
            SaleActivityAction.SALE_DISCARDED ->
                saleActivityBackfillEvent.reason?.let { mapOf(SaleActivityDetail.REASON to it) }.orEmpty()

            SaleActivityAction.LINE_ADDED -> productDetail + (
                SaleActivityDetail.QUANTITY to renderedQuantity(
                    quantityBreakdown!!,
                    saleActivityBackfillEvent.afterValue!!,
                    saleActivityBackfillEvent.unitId!!
                )
            )

            SaleActivityAction.LINE_QUANTITY_CHANGED -> productDetail + changeDetails(
                renderedQuantity(
                    quantityBreakdown!!,
                    saleActivityBackfillEvent.beforeValue!!,
                    saleActivityBackfillEvent.previousUnitId!!
                ),
                renderedQuantity(
                    quantityBreakdown,
                    saleActivityBackfillEvent.afterValue!!,
                    saleActivityBackfillEvent.unitId!!
                )
            )

            SaleActivityAction.LINE_UNIT_CHANGED ->
                productDetail +
                    changeDetails(saleActivityBackfillEvent.beforeValue, saleActivityBackfillEvent.afterValue)

            SaleActivityAction.LINE_REMOVED -> productDetail

            SaleActivityAction.ADJUSTMENT_ADDED,
            SaleActivityAction.ADJUSTMENT_REMOVED -> mapOf(
                SaleActivityDetail.ADJUSTMENT_REASON_ID to saleActivityBackfillEvent.adjustmentReasonId?.toString(),
                SaleActivityDetail.LINE_SCOPED to saleActivityBackfillEvent.lineScoped,
            )

            SaleActivityAction.PAYMENT_ADDED,
            SaleActivityAction.PAYMENT_VOIDED -> paymentDetails(saleActivityBackfillEvent, paymentMethodNamesById)

            else -> emptyMap()
        }
        return actionDetails + (SaleActivityDetail.BACKFILLED to true)
    }

    private fun paymentDetails(
        saleActivityBackfillEvent: SaleActivityBackfillEvent,
        paymentMethodNamesById: Map<UUID, String>,
    ): Map<SaleActivityDetail, Any?> {
        val paymentMethodName = paymentMethodNamesById.getValue(saleActivityBackfillEvent.paymentMethodId!!)
        val paymentDetails = mapOf(
            SaleActivityDetail.PAYMENT_METHOD to paymentMethodName,
            SaleActivityDetail.AMOUNT to DisplayFormatters.formatCurrency(saleActivityBackfillEvent.amount!!),
        )
        val voidReasonDetails = saleActivityBackfillEvent.reason
            ?.let { mapOf(SaleActivityDetail.REASON to it) }
            .orEmpty()
        return paymentDetails + voidReasonDetails
    }

    private fun renderedQuantity(quantityBreakdown: QuantityBreakdown, quantityText: String, unitId: UUID): String =
        quantityBreakdown.renderUserProvided(BigDecimal(quantityText), unitId)

    // Postgres writes the UTC time as 2026-01-05T10:00:00.5Z; the live recorder writes Instant.toString(). Parsing and
    // printing it again leaves one spelling for both.
    private fun utcInstantText(utcText: String?): String? = utcText?.let { Instant.parse(it).toString() }
}
