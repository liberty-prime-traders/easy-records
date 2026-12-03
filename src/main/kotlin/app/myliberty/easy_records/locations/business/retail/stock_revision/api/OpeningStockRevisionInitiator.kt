package app.myliberty.easy_records.locations.business.retail.stock_revision.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockDeclarationFetcher
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockResponseDto
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockService
import app.myliberty.easy_records.locations.business.retail.stock_revision.ConsumerCostRestatementPropagator
import app.myliberty.easy_records.locations.business.retail.stock_revision.OpeningStockRevisionAssessor
import app.myliberty.easy_records.locations.business.retail.stock_revision.OpeningStockRevisionHandlerForKafka
import app.myliberty.easy_records.locations.business.retail.stock_revision.RevisionSourceWording
import app.myliberty.easy_records.locations.business.retail.stock_revision.StockLayerReviser
import app.myliberty.easy_records.locations.business.retail.stock_revision.StockLayerRevisionRequest
import app.myliberty.easy_records.locations.business.retail.stock_revision.StockRevisionSourceType
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.locations.business.core.lock.api.EntityAdvisoryLock
import app.myliberty.easy_records.util.business.lock.LockNamespaces
import app.myliberty.easy_records.util.exceptions.BlockedChangeException
import org.springframework.stereotype.Service

@Service
@TransactionalOnLocationSchema
class OpeningStockRevisionInitiator(
    private val openingStockDeclarationFetcher: OpeningStockDeclarationFetcher,
    private val openingStockService: OpeningStockService,
    private val entityAdvisoryLock: EntityAdvisoryLock,
    private val openingStockRevisionAssessor: OpeningStockRevisionAssessor,
    private val stockLayerReviser: StockLayerReviser,
    private val openingStockRevisionHandlerForKafka: OpeningStockRevisionHandlerForKafka,
    private val consumerCostRestatementPropagator: ConsumerCostRestatementPropagator,
) {

    fun initiateOpeningStockRevision(openingStockRevisionRequest: OpeningStockRevisionRequest): OpeningStockResponseDto {
        val reason = StringUtils.getValueOrException(
            openingStockRevisionRequest.reason,
            "Enter the reason for this change."
        )
        val openingStockDeclaration = openingStockDeclarationFetcher.getById(openingStockRevisionRequest.openingStockId)
        entityAdvisoryLock.acquire(LockNamespaces.PRODUCT, openingStockDeclaration.locationProductId)

        val assessment = openingStockRevisionAssessor.assess(openingStockRevisionRequest)
        BlockedChangeException.throwIfAny(assessment.blockingProblems)
        val validatedOpeningStockRevision = requireNotNull(assessment.validatedOpeningStockRevision)

        val stockRevisionOutcome = stockLayerReviser.revise(
            StockLayerRevisionRequest(
                sourceType = StockRevisionSourceType.OPENING_STOCK,
                sourceReferenceNumber = validatedOpeningStockRevision.openingStockReferenceNumber,
                locationProductId = validatedOpeningStockRevision.locationProductId,
                stockEntryBeingRevisedId = validatedOpeningStockRevision.stockEntryBeingRevisedId,
                reason = reason,
                stockReplacementLayerRequestFactory =
                    OpeningStockRevisionAssessor.replacementLayerRequestFactoryOf(validatedOpeningStockRevision),
                sourceWording = RevisionSourceWording.OPENING_STOCK,
            )
        )
        openingStockRevisionHandlerForKafka.publish(
            stockRevisionOutcome.stockRevision,
            validatedOpeningStockRevision.previousTotalCost,
            validatedOpeningStockRevision.replacementTotalCost
        )
        consumerCostRestatementPropagator.propagate(stockRevisionOutcome)
        return openingStockService.getById(validatedOpeningStockRevision.openingStockId)
    }
}
