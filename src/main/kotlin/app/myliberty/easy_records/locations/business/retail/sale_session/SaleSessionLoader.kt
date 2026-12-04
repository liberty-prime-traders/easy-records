package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleDataFetcher
import app.myliberty.easy_records.locations.business.retail.sale_adjustment.api.SaleAdjustmentFetcher
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentFetcher
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionPayment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class SaleSessionLoader(
    private val saleDataFetcher: SaleDataFetcher,
    private val saleAdjustmentFetcher: SaleAdjustmentFetcher,
    private val salePaymentFetcher: SalePaymentFetcher,
    private val salePaymentIntentService: SalePaymentIntentService,
    private val domainToSessionMapper: DomainToSessionMapper,
    private val saleSessionStockOverlay: SaleSessionStockOverlay,
) {

    fun newSession(sessionId: UUID, contactId: UUID): SaleSession {
        val emptyHeader = SaleSessionHeader(
            contactId = contactId,
            soldById = null,
            dateSold = null,
            notes = null,
            referenceNumber = null
        )
        return finish(SaleSessionBuilder(sessionId).withHeader(emptyHeader))
    }

    fun loadFromSale(sessionId: UUID, saleId: UUID): SaleSession {
        val saleHeader = saleDataFetcher.getSaleHeader(saleId)
        val saleLineSnapshots = saleDataFetcher.getSaleLines(saleId)
        val saleAdjustmentSnapshots = saleAdjustmentFetcher.getAdjustments(saleId)
        val salePaymentSnapshots = salePaymentFetcher.getPaymentSnapshots(saleId)

        val saleSessionLines = SaleLineRanker.alphabetical(
            saleLineSnapshots.map(domainToSessionMapper::toSaleSessionLine)
        )
        val relatedSaleLineIdentityBySaleLineId = saleSessionLines.associate { it.identity.id!! to it.identity }
        val saleSessionAdjustments = saleAdjustmentSnapshots.map { adjustmentSnapshot ->
            domainToSessionMapper.toSaleSessionAdjustment(adjustmentSnapshot, relatedSaleLineIdentityBySaleLineId)
        }
        val postedSessionPayments = salePaymentSnapshots.map(domainToSessionMapper::toSaleSessionPayment)
        val saleSessionPayments = postedSessionPayments + pendingIntentPayments(saleHeader.id)

        return finish(
            SaleSessionBuilder(sessionId)
                .linkedToPersistedSale(saleHeader.id, saleHeader.version, saleHeader.status)
                .withHeader(domainToSessionMapper.toSaleSessionHeader(saleHeader))
                .withSaleLines(saleSessionLines)
                .withSaleAdjustments(saleSessionAdjustments)
                .withSalePayments(saleSessionPayments)
        )
    }

    // A pending intent keeps the key it was written under, so removing it from the rebuilt session finds its row.
    private fun pendingIntentPayments(saleId: UUID): List<SaleSessionPayment> =
        salePaymentIntentService.listPendingForSale(saleId).map { pendingIntent ->
            SaleSessionPayment(
                identity = SessionIdentity(transientId = pendingIntent.sessionPaymentKey),
                paymentMethodId = pendingIntent.paymentMethodId,
                amount = pendingIntent.amount,
                reference = pendingIntent.reference,
                paymentDate = pendingIntent.paymentDate,
            )
        }

    private fun finish(saleSessionBuilder: SaleSessionBuilder): SaleSession =
        saleSessionStockOverlay.populate(saleSessionBuilder.build())
}
