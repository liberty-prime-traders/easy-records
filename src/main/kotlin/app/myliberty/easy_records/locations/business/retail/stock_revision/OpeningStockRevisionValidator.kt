package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductUnitRequestDto
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockCosting
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockDeclarationFetcher
import app.myliberty.easy_records.locations.business.retail.stock.api.read.CurrentOpeningStockLayerFetcher
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.OpeningStockRevisionRequest
import app.myliberty.easy_records.organizations.business.core.fiscal_period.api.FiscalPeriodService
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.Decimals
import app.myliberty.easy_records.util.exceptions.BlockingProblem
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.ExactQuantity
import org.springframework.stereotype.Component
import java.math.BigDecimal

@Component
@TransactionalOnLocationSchema(readOnly = true)
class OpeningStockRevisionValidator(
    private val openingStockDeclarationFetcher: OpeningStockDeclarationFetcher,
    private val currentOpeningStockLayerFetcher: CurrentOpeningStockLayerFetcher,
    private val locationProductDataFetcher: LocationProductDataFetcher,
    private val locationProductService: LocationProductService,
    private val fiscalPeriodService: FiscalPeriodService,
) {

    fun validate(openingStockRevisionRequest: OpeningStockRevisionRequest): OpeningStockRevisionValidation {
        val openingStockDeclaration = openingStockDeclarationFetcher.getById(openingStockRevisionRequest.openingStockId)
        val openingStockReferenceNumber = openingStockDeclaration.referenceNumber
        val locationProductId = openingStockDeclaration.locationProductId

        val today = DateTimes.Local.Now.organization()
        if (fiscalPeriodService.findOpenForDate(today) == null) {
            return rejected(openingStockReferenceNumber, "No open fiscal period for date $today.", "Nothing can be saved.")
        }
        try {
            locationProductService.guardAllActive(listOf(locationProductId))
        } catch (_: LibertyGenericException) {
            return rejected(openingStockReferenceNumber, "The product is not active.", "Nothing can be saved.")
        }
        val unitRequest = LocationProductUnitRequestDto(locationProductId, openingStockRevisionRequest.quantityUnitId)
        val costUnitRequest = LocationProductUnitRequestDto(locationProductId, openingStockRevisionRequest.resolvedCostUnitId)
        val storageUnitsByUnitRequest = try {
            locationProductDataFetcher.getStorageUnitsByRequest(listOf(unitRequest, costUnitRequest).distinct())
        } catch (unitRefusal: LibertyGenericException) {
            return rejected(openingStockReferenceNumber, unitRefusal.message, "Nothing can be saved.")
        }
        val storageUnitsPerUserProvidedUnit = storageUnitsByUnitRequest.getValue(unitRequest)
        val currentLayer = currentOpeningStockLayerFetcher.requireByDocumentReference(openingStockReferenceNumber)
        val userProvidedQuantity = openingStockRevisionRequest.userProvidedQuantity.toBigDecimal()
        val totalCost = OpeningStockCosting.totalCostOf(
            userProvidedQuantity,
            storageUnitsPerUserProvidedUnit,
            openingStockRevisionRequest.unitCost.toBigDecimal(),
            storageUnitsByUnitRequest.getValue(costUnitRequest)
        )
        val previousStorageQuantity = ExactQuantity.ofStorage(currentLayer.storageBatchSize)
        val replacementStorageQuantity =
            ExactQuantity.ofStorageFromUserProvided(userProvidedQuantity, storageUnitsPerUserProvidedUnit)
        if (openingStockRevisionRequest.quantityUnitId == currentLayer.unitId
            && replacementStorageQuantity == previousStorageQuantity
            && totalCost.compareTo(currentLayer.batchCost) == 0
        ) {
            return rejected(
                openingStockReferenceNumber,
                "The quantity, unit and cost match the current opening stock.",
                "There is nothing to revise."
            )
        }
        val previousUserProvidedQuantity = Decimals.Scale4.divide(
            currentLayer.storageBatchSize, BigDecimal(currentLayer.storageUnitsPerUserProvidedUnit)
        )
        return OpeningStockRevisionValidation.Accepted(
            ValidatedOpeningStockRevision(
                openingStockId = openingStockDeclaration.id,
                openingStockReferenceNumber = openingStockReferenceNumber,
                locationProductId = locationProductId,
                stockEntryBeingRevisedId = currentLayer.stockEntryId,
                previousUserProvidedQuantity = previousUserProvidedQuantity,
                previousUnitId = currentLayer.unitId,
                previousUnitCost = Decimals.Scale4.divide(currentLayer.batchCost, previousUserProvidedQuantity),
                previousTotalCost = currentLayer.batchCost,
                previousStorageQuantity = previousStorageQuantity,
                replacementUserProvidedQuantity = userProvidedQuantity,
                replacementUnitId = openingStockRevisionRequest.quantityUnitId,
                replacementUnitCost = Decimals.Scale4.divide(totalCost, userProvidedQuantity),
                replacementStorageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
                replacementTotalCost = totalCost,
            )
        )
    }

    private fun rejected(documentReference: String, description: String, effect: String) =
        OpeningStockRevisionValidation.Rejected(listOf(BlockingProblem(documentReference, description, effect)))
}
