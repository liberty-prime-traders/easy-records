package app.myliberty.easy_records.locations.business.retail.stock_transfer

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.stock.api.updater.StockTransferStockUpdater
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferStatus
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import java.util.UUID

@Component
class StockTransferSchemaGateway(
    private val stockTransferDispatchRepository: StockTransferDispatchRepository,
    private val stockTransferDispatchLineRepository: StockTransferDispatchLineRepository,
    private val stockTransferReceiptRepository: StockTransferReceiptRepository,
    private val stockTransferReceiptLineRepository: StockTransferReceiptLineRepository,
    private val reconciledTransferLineFetcher: ReconciledTransferLineFetcher,
    private val locationProductDataFetcher: LocationProductDataFetcher,
    private val stockTransferStockUpdater: StockTransferStockUpdater,
) {

    @TransactionalOnLocationSchema(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    fun readBaseUnitIdsByOrgProductId(orgProductIds: Collection<UUID>): Map<UUID, UUID> =
        locationProductDataFetcher.getBaseUnitIdsByOrgProductIds(orgProductIds)


    @TransactionalOnLocationSchema(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    fun readDispatchLine(dispatchLineReferenceNumber: String): StockTransferDispatchLineEntity =
        stockTransferDispatchLineRepository.findByReferenceNumber(dispatchLineReferenceNumber)
            ?: throw LibertyGenericException("Dispatch line $dispatchLineReferenceNumber not found")

    @TransactionalOnLocationSchema(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    fun readDispatchAndLines(orderReferenceNumber: String): DispatchWithLines {
        val dispatch = stockTransferDispatchRepository.findByStockTransferOrderRef(orderReferenceNumber)
            ?: throw LibertyGenericException("Dispatch not found for order $orderReferenceNumber")
        val lines = stockTransferDispatchLineRepository.findByStockTransferDispatchId(dispatch.requiredId())
        return DispatchWithLines(dispatch, lines)
    }

    @TransactionalOnLocationSchema(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    fun readReceiptSnapshot(orderReferenceNumber: String): ReceiptSnapshot? {
        val receipt = stockTransferReceiptRepository.findByStockTransferOrderRef(orderReferenceNumber) ?: return null
        val confirmedDispatchLineReferenceNumbers = stockTransferReceiptLineRepository
            .findByStockTransferReceiptId(receipt.requiredId())
            .map { it.stockTransferDispatchLineRef }
            .toSet()
        return ReceiptSnapshot(
            id = receipt.requiredId(),
            referenceNumber = receipt.requiredReference(),
            status = receipt.status,
            receivedById = receipt.receivedById,
            receivedAt = receipt.receivedAt,
            notes = receipt.notes,
            confirmedDispatchLineReferenceNumbers = confirmedDispatchLineReferenceNumbers
        )
    }

    @TransactionalOnLocationSchema(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    fun buildDispatchWithLines(orderReferenceNumber: String, isDraft: Boolean, confirmedDispatchLineReferenceNumbers: Set<String>): DispatchWithReconciledLines {
        val dispatch = stockTransferDispatchRepository.findByStockTransferOrderRef(orderReferenceNumber)
            ?: throw LibertyGenericException("Dispatch not found for order $orderReferenceNumber")
        val lines = if (isDraft) {
            reconciledTransferLineFetcher.draftLines(dispatch.requiredId())
        } else {
            reconciledTransferLineFetcher.dispatchLines(dispatch.requiredId(), confirmedDispatchLineReferenceNumbers)
        }
        return DispatchWithReconciledLines(dispatch = dispatch.toDomainDto(), lines = lines)
    }

    @TransactionalOnLocationSchema(propagation = Propagation.REQUIRES_NEW)
    fun markDispatchCompleted(orderReferenceNumber: String) {
        val dispatch = stockTransferDispatchRepository.findByStockTransferOrderRef(orderReferenceNumber) ?: return
        dispatch.status = StockTransferStatus.COMPLETED
        stockTransferDispatchRepository.save(dispatch)
    }

    // The restore and the status share one transaction, so a blocked restore leaves the dispatch DISPATCHED
    @TransactionalOnLocationSchema(propagation = Propagation.REQUIRES_NEW)
    fun cancelDispatch(orderReferenceNumber: String): String {
        val dispatch = stockTransferDispatchRepository.findByStockTransferOrderRef(orderReferenceNumber)
            ?: throw LibertyGenericException("Dispatch not found for order $orderReferenceNumber")
        val dispatchLineReferences = stockTransferDispatchLineRepository
            .findByStockTransferDispatchId(dispatch.requiredId())
            .map { it.requiredReference() }
        stockTransferStockUpdater.restoreStockForLines(dispatch.requiredReference(), dispatchLineReferences)
        dispatch.status = StockTransferStatus.CANCELLED
        stockTransferDispatchRepository.save(dispatch)
        return dispatch.requiredReference()
    }
}

data class DispatchWithLines(
    val dispatch: StockTransferDispatchEntity,
    val lines: List<StockTransferDispatchLineEntity>
)

data class DispatchWithReconciledLines(
    val dispatch: StockTransferDispatchDomainDto,
    val lines: List<ReconciledTransferLine>
)
