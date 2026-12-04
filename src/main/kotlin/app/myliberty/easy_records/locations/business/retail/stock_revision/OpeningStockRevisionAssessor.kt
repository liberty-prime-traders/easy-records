package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.location_product.api.ProductStockBreakdownProvider
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.OpeningStockRevisionRequest
import org.springframework.stereotype.Component

@Component
@TransactionalOnLocationSchema(readOnly = true)
class OpeningStockRevisionAssessor(
    private val openingStockRevisionValidator: OpeningStockRevisionValidator,
    private val productStockBreakdownProvider: ProductStockBreakdownProvider,
    private val replayOnRevisedLayerAssessor: ReplayOnRevisedLayerAssessor,
) {

    fun assess(openingStockRevisionRequest: OpeningStockRevisionRequest): OpeningStockRevisionAssessment {
        val validation = openingStockRevisionValidator.validate(openingStockRevisionRequest)
        if (validation is OpeningStockRevisionValidation.Rejected) {
            return OpeningStockRevisionAssessment(null, null, validation.problems)
        }
        val validatedOpeningStockRevision =
            (validation as OpeningStockRevisionValidation.Accepted).validatedOpeningStockRevision
        val layerRevisionAssessment = replayOnRevisedLayerAssessor.assess(
            LayerRevisionAssessmentRequest(
                stockEntryBeingRevisedId = validatedOpeningStockRevision.stockEntryBeingRevisedId,
                locationProductId = validatedOpeningStockRevision.locationProductId,
                quantityBreakdown = productStockBreakdownProvider.forLocationProduct(
                    validatedOpeningStockRevision.locationProductId
                ),
                replacementStorageQuantity = validatedOpeningStockRevision.replacementStorageQuantity,
                storageQuantityChange = validatedOpeningStockRevision.storageQuantityChange,
                previewReplacementLayerRequestFactory = replacementLayerRequestFactoryOf(
                    validatedOpeningStockRevision
                ),
                sourceWording = RevisionSourceWording.OPENING_STOCK,
            )
        )
        return OpeningStockRevisionAssessment(validatedOpeningStockRevision, layerRevisionAssessment)
    }

    companion object {
        fun replacementLayerRequestFactoryOf(validatedOpeningStockRevision: ValidatedOpeningStockRevision) =
            StockReplacementLayerRequestFactory { stockRevisionReferenceNumber ->
                OpeningStockReplacementLayerRequests.of(
                    locationProductId = validatedOpeningStockRevision.locationProductId,
                    openingStockReferenceNumber = validatedOpeningStockRevision.openingStockReferenceNumber,
                    stockRevisionReferenceNumber = stockRevisionReferenceNumber,
                    userProvidedQuantity = validatedOpeningStockRevision.replacementUserProvidedQuantity,
                    unitId = validatedOpeningStockRevision.replacementUnitId,
                    storageUnitsPerUserProvidedUnit = validatedOpeningStockRevision.replacementStorageUnitsPerUserProvidedUnit,
                    totalCost = validatedOpeningStockRevision.replacementTotalCost,
                    revisedStockEntryId = validatedOpeningStockRevision.stockEntryBeingRevisedId,
                )
            }
    }
}
