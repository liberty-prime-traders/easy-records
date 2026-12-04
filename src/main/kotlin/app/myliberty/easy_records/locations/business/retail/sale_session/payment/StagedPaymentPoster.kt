package app.myliberty.easy_records.locations.business.retail.sale_session.payment

import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.commit.SaleSessionDraftSaver
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * The one place that decides when the payments staged on a draft session post to the sale.
 *
 * - Named customer: they post as soon as they exist. The draft is saved, and the save posts every staged payment.
 * - Walk-in: nothing posts. The payments stay staged until the sale is confirmed, and a draft is saved only when the
 *   sale does not exist yet, so the first payment has a sale for its intent to belong to.
 *
 * The payment handler calls it for every payment added, and the header handler calls it when a customer is chosen
 * after walk-in payments were taken.
 */
@Component
class StagedPaymentPoster(
    private val saleSessionDraftSaver: SaleSessionDraftSaver,
    private val salePaymentIntentService: SalePaymentIntentService,
) {

    // attachSaleToPaymentIntents must run before confirmPosted, which can only confirm an intent that exists.
    fun postStagedPayments(saleSession: SaleSession, attachSaleToPaymentIntents: (UUID) -> Unit = {}): SaleSession {
        val draftSaveOutcome = if (needsDraftSave(saleSession)) {
            saleSessionDraftSaver.validateAndSave(saleSession)
        } else {
            SaleSessionDraftSaver.DraftSaveOutcome(saleSession, emptyMap())
        }
        val postedSaleSession = draftSaveOutcome.saleSession
        val saleId = postedSaleSession.saleId ?: return postedSaleSession
        attachSaleToPaymentIntents(saleId)
        salePaymentIntentService.confirmPosted(saleId, draftSaveOutcome.postedSalePaymentIdsBySessionPaymentKey)
        return postedSaleSession
    }

    private fun needsDraftSave(saleSession: SaleSession): Boolean =
        saleSession.salePayments.any { !it.identity.isPersisted() } &&
            (saleSession.saleId == null || !saleSession.isWalkIn())
}
