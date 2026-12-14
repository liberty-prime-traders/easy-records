package app.myliberty.easy_records.locations.business.retail.sale_session.consolidation

import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionAdjustment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import java.util.UUID

data class ReviewedProductLines(
    val locationProductIds: Set<UUID>,
    val saleLines: List<SaleSessionLine>,
    val saleAdjustments: List<SaleSessionAdjustment>,
    val sourceSaleReferencesOnFormByLocationProductId: Map<UUID, Set<String>>,
) {

    fun carriesSourceLine(locationProductId: UUID, sourceSaleReference: String): Boolean {
        val productWasReviewed = locationProductIds.contains(locationProductId)
        if (!productWasReviewed) return true
        val sourceSaleReferencesOnForm = sourceSaleReferencesOnFormByLocationProductId[locationProductId].orEmpty()
        return sourceSaleReferencesOnForm.contains(sourceSaleReference)
    }

    companion object {
        val NONE = ReviewedProductLines(emptySet(), emptyList(), emptyList(), emptyMap())

        // A product whose lines were all removed was still reviewed, so its source lines are not recomputed back in.
        fun of(pendingSession: SaleSession): ReviewedProductLines {
            val pendingConsolidation = pendingSession.requiredPendingConsolidation()
            val removedLocationProductIds = pendingConsolidation.removedSaleLines
                .map { it.saleLine.locationProductId }
            return ReviewedProductLines(
                locationProductIds = pendingSession.saleLines.map { it.locationProductId }.toSet() +
                    removedLocationProductIds,
                saleLines = pendingSession.saleLines,
                saleAdjustments = pendingSession.saleAdjustments,
                sourceSaleReferencesOnFormByLocationProductId = sourceSaleReferencesOnFormOf(
                    pendingSession.saleLines,
                    pendingConsolidation.sourceSaleReferenceByLineKey,
                ),
            )
        }

        private fun sourceSaleReferencesOnFormOf(
            saleLines: List<SaleSessionLine>,
            sourceSaleReferenceByLineKey: Map<UUID, String>,
        ): Map<UUID, Set<String>> = saleLines
            .map { saleLine -> saleLine.locationProductId to sourceSaleReferenceByLineKey.getValue(saleLine.lineKey) }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, sourceSaleReferences) -> sourceSaleReferences.toSet() }
    }
}
