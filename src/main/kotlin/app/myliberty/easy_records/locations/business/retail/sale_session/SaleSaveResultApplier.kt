package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleSaveResult
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.util.business.DateTimes

object SaleSaveResultApplier {

    fun apply(saleSession: SaleSession, saleSaveResult: SaleSaveResult): SaleSession {
        val now = DateTimes.Offset.Now.organization()
        val userId = SessionContextProvider.getUserId()
        return saleSession.copy(
            saleId = saleSaveResult.saleId,
            saleVersion = saleSaveResult.newVersion,
            productsReservedAtVersion = saleSession.productsVersion,
            originalStatus = saleSaveResult.saleStatus,
            lastUpdatedAt = now,
            lastAccessedAt = now,
            lastAccessedById = userId,
            header = saleSession.header.copy(
                referenceNumber = saleSaveResult.saleReferenceNumber,
                dateSold = saleSaveResult.dateSold,
                soldById = saleSaveResult.soldById,
            ),
            saleLines = saleSession.saleLines.map { saleSessionLine ->
                val newSaleLineId = saleSaveResult.saleLineIdsByClientKey[saleSessionLine.identity.key()]
                if (newSaleLineId != null && !saleSessionLine.identity.isPersisted()) {
                    saleSessionLine.copy(identity = SessionIdentity.persisted(newSaleLineId))
                } else saleSessionLine
            },
            saleAdjustments = saleSession.saleAdjustments.map { saleSessionAdjustment ->
                val newSaleAdjustmentId = saleSaveResult.saleAdjustmentIdsByClientKey[saleSessionAdjustment.identity.key()]
                val updatedIdentity = if (newSaleAdjustmentId != null && !saleSessionAdjustment.identity.isPersisted()) {
                    SessionIdentity.persisted(newSaleAdjustmentId)
                } else saleSessionAdjustment.identity
                val updatedRelatedSaleLineIdentity = saleSessionAdjustment.relatedSaleLineIdentity?.let { relatedSaleLineIdentity ->
                    val newSaleLineId = saleSaveResult.saleLineIdsByClientKey[relatedSaleLineIdentity.key()]
                    if (newSaleLineId != null && !relatedSaleLineIdentity.isPersisted()) {
                        SessionIdentity.persisted(newSaleLineId)
                    } else relatedSaleLineIdentity
                }
                saleSessionAdjustment.copy(identity = updatedIdentity, relatedSaleLineIdentity = updatedRelatedSaleLineIdentity)
            },
            salePayments = saleSession.salePayments.map { saleSessionPayment ->
                val persistedSalePayment = saleSaveResult.persistedSalePaymentsByClientKey[saleSessionPayment.identity.key()]
                if (persistedSalePayment != null && !saleSessionPayment.identity.isPersisted()) {
                    saleSessionPayment.copy(
                        identity = SessionIdentity.persisted(persistedSalePayment.id),
                        paymentDate = persistedSalePayment.paymentDate,
                    )
                } else saleSessionPayment
            },
        )
    }
}
