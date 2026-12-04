package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.delivery.api.PurchaseDeliveryLineReplaceRequest
import app.myliberty.easy_records.locations.business.retail.delivery.api.PurchaseDeliveryLineReplacer
import app.myliberty.easy_records.locations.business.retail.delivery.api.ValidatedDeliveryLineRevisionDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.ProductStockBreakdownProvider
import app.myliberty.easy_records.locations.business.retail.stock.api.read.DeliveryLineStockInspector
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.DeliveryLineRevisionRequest
import org.springframework.stereotype.Component
import java.util.UUID

@Component
@TransactionalOnLocationSchema(readOnly = true)
class DeliveryLineRevisionAssessor(
    private val purchaseDeliveryLineReplacer: PurchaseDeliveryLineReplacer,
    private val deliveryLineStockInspector: DeliveryLineStockInspector,
    private val productStockBreakdownProvider: ProductStockBreakdownProvider,
    private val replayOnRevisedLayerAssessor: ReplayOnRevisedLayerAssessor,
) {

    fun assess(deliveryLineRevisionRequest: DeliveryLineRevisionRequest): DeliveryLineRevisionAssessment {
        val validatedDeliveryLineRevision = purchaseDeliveryLineReplacer.validateRevisionReportingProblems(
            PurchaseDeliveryLineReplaceRequest(
                revisedDeliveryLineId = deliveryLineRevisionRequest.revisedDeliveryLineId,
                userProvidedQuantityDelivered = deliveryLineRevisionRequest.userProvidedQuantityDelivered,
                unitId = deliveryLineRevisionRequest.unitId,
                unitCost = deliveryLineRevisionRequest.unitCost,
            )
        )
        val quantityBreakdown = productStockBreakdownProvider.forLocationProduct(
            validatedDeliveryLineRevision.locationProductId
        )
        if (validatedDeliveryLineRevision.problems.isNotEmpty()) {
            return DeliveryLineRevisionAssessment.of(
                validatedDeliveryLineRevision, quantityBreakdown, ReplayResult(emptyList(), emptyList()), null
            )
        }
        val stockEntryBeingRevisedId = deliveryLineStockInspector.getStockEntryId(
            validatedDeliveryLineRevision.deliveryReferenceNumber,
            validatedDeliveryLineRevision.revisedLineReferenceNumber
        )
        val layerRevisionAssessment = replayOnRevisedLayerAssessor.assess(
            LayerRevisionAssessmentRequest(
                stockEntryBeingRevisedId = stockEntryBeingRevisedId,
                locationProductId = validatedDeliveryLineRevision.locationProductId,
                quantityBreakdown = quantityBreakdown,
                replacementStorageQuantity = validatedDeliveryLineRevision.replacementStorageQuantity,
                storageQuantityChange = validatedDeliveryLineRevision.storageQuantityChange,
                previewReplacementLayerRequestFactory = previewReplacementLayerRequestFactoryOf(
                    validatedDeliveryLineRevision, stockEntryBeingRevisedId
                ),
            )
        )
        return DeliveryLineRevisionAssessment(validatedDeliveryLineRevision, layerRevisionAssessment)
    }

    private fun previewReplacementLayerRequestFactoryOf(
        validatedDeliveryLineRevision: ValidatedDeliveryLineRevisionDto,
        stockEntryBeingRevisedId: UUID
    ) = StockReplacementLayerRequestFactory { stockRevisionReferenceNumber ->
        DeliveryReplacementLayerRequests.of(
            locationProductId = validatedDeliveryLineRevision.locationProductId,
            deliveryReferenceNumber = validatedDeliveryLineRevision.deliveryReferenceNumber,
            replacementLineReferenceNumber = PREVIEW_REFERENCE,
            stockRevisionReferenceNumber = stockRevisionReferenceNumber,
            userProvidedQuantityDelivered = validatedDeliveryLineRevision.userProvidedQuantityDelivered,
            unitId = validatedDeliveryLineRevision.unitId,
            storageUnitsPerUserProvidedUnit = validatedDeliveryLineRevision.storageUnitsPerUserProvidedUnit,
            unitCost = validatedDeliveryLineRevision.unitCost,
            revisedStockEntryId = stockEntryBeingRevisedId,
        )
    }
}
