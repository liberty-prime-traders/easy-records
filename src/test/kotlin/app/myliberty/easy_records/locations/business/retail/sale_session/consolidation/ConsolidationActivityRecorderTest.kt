package app.myliberty.easy_records.locations.business.retail.sale_session.consolidation

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleLineDto
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SucceededSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import java.math.BigDecimal
import java.util.UUID

class ConsolidationActivityRecorderTest {

    private val breakdown = mock(QuantityBreakdown::class.java) { invocation ->
        when (invocation.method.name) {
            "renderUserProvided" -> "${invocation.getArgument<BigDecimal>(0).toPlainString()} Pieces"
            "render" -> {
                val storageQuantity = invocation.getArgument<ExactQuantity>(0).toStorageQuantity()
                "${storageQuantity.stripTrailingZeros().toPlainString()} Pieces"
            }
            else -> null
        }
    }
    private val quantityBreakdownFactory = mock(QuantityBreakdownFactory::class.java) { invocation ->
        when (invocation.method.name) {
            "forBaseUnits" -> invocation.getArgument<Collection<UUID>>(0).associateWith { breakdown }
            else -> null
        }
    }
    private val failedRows = mutableListOf<FailedRow>()
    private val succeededRows =
        mutableListOf<Triple<SaleActivityContext, SaleActivityAction, Map<SaleActivityDetail, Any?>?>>()
    private val saleActivityRecorder = mock(SaleActivityRecorder::class.java) { invocation ->
        when (invocation.method.name) {
            "recordSucceeded" -> {
                succeededRows += Triple(invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2))
                null
            }
            "recordSucceededAll" -> {
                invocation.getArgument<List<SucceededSaleActivity>>(0).forEach {
                    succeededRows += Triple(it.context, it.action, it.details)
                }
                null
            }
            "recordFailed" -> {
                failedRows += FailedRow(
                    context = invocation.getArgument(0),
                    action = invocation.getArgument(1),
                    code = invocation.getArgument<SaleFailureCode>(2).code,
                    involvedSaleIds = invocation.getArgument(4),
                )
                null
            }
            "recordFailedInNewSession" -> {
                failedRows += FailedRow(
                    context = null,
                    action = invocation.getArgument(0),
                    code = invocation.getArgument<SaleFailureCode>(1).code,
                    involvedSaleIds = invocation.getArgument(3),
                )
                null
            }
            else -> null
        }
    }
    private val consolidationActivityRecorder = ConsolidationActivityRecorder(saleActivityRecorder, quantityBreakdownFactory)

    private data class FailedRow(
        val context: SaleActivityContext?,
        val action: SaleActivityAction,
        val code: String,
        val involvedSaleIds: Set<UUID>,
    )

    @Test
    fun `a started consolidation writes a started row under the new session`() {
        val context = SaleActivityContext(UUID.randomUUID(), 4L, setOf(UUID.randomUUID()))

        consolidationActivityRecorder.recordStarted(context, listOf("SA000012", "SA000009"))

        assertEquals(listOf(context), succeededRows.map { it.first })
        assertEquals(SaleActivityAction.CONSOLIDATION_STARTED, succeededRows.single().second)
        assertEquals(mapOf(SaleActivityDetail.CONSOLIDATING to "SA000009, SA000012"), succeededRows.single().third)
    }

    @Test
    fun `a failed selection records a failed row in a session of its own against every requested sale`() {
        val requestedSaleId = UUID.randomUUID()
        val saleIdNamedByFailure = UUID.randomUUID()
        val failure = SaleFailure(
            SaleFailureCode.Consolidation.SALE_NOT_CONSOLIDATABLE,
            "Sale cannot be consolidated",
            saleIds = setOf(saleIdNamedByFailure),
        )

        consolidationActivityRecorder.recordStartFailed(setOf(requestedSaleId), failure)

        val row = failedRows.single()
        assertEquals(null, row.context)
        assertEquals(SaleActivityAction.CONSOLIDATION_STARTED, row.action)
        assertEquals(setOf(requestedSaleId, saleIdNamedByFailure), row.involvedSaleIds)
        assertEquals(SaleFailureCode.Consolidation.SALE_NOT_CONSOLIDATABLE.code, row.code)
    }

    @Test
    fun `a failed generate writes one failed row per source sale`() {
        val firstSourceSaleId = UUID.randomUUID()
        val secondSourceSaleId = UUID.randomUUID()
        val pendingContext = SaleActivityContext(UUID.randomUUID(), 4L, emptySet())

        consolidationActivityRecorder.recordGenerateFailed(
            pendingContext,
            setOf(firstSourceSaleId, secondSourceSaleId),
            SaleFailure(SaleFailureCode.Consolidation.PRODUCTS_NOT_COMBINABLE_FIX, "Fix the issues listed first"),
        )

        assertEquals(listOf(setOf(firstSourceSaleId, secondSourceSaleId)), failedRows.map { it.involvedSaleIds })
        assertEquals(SaleActivityAction.CONSOLIDATION_GENERATED, failedRows.first().action)
    }

    @Test
    fun `a failed generate with no pending context writes nothing`() {
        consolidationActivityRecorder.recordGenerateFailed(
            null,
            setOf(UUID.randomUUID()),
            SaleFailure(SaleFailureCode.Consolidation.PRODUCTS_NOT_COMBINABLE_FIX, "Fix the issues listed first"),
        )

        assertEquals(0, failedRows.size)
        verifyNoInteractions(saleActivityRecorder)
    }

    @Test
    fun `a discarded consolidation writes a discarded row`() {
        val pendingContext = SaleActivityContext(UUID.randomUUID(), 4L, emptySet())

        consolidationActivityRecorder.recordDiscarded(pendingContext)

        assertEquals(SaleActivityAction.CONSOLIDATION_DISCARDED, succeededRows.single().second)
        assertEquals(pendingContext, succeededRows.single().first)
    }

    @Test
    fun `a generated consolidation writes a generated row on the draft listing the sales it consolidates`() {
        val draftContext = SaleActivityContext(UUID.randomUUID(), 5L, setOf(UUID.randomUUID()))

        consolidationActivityRecorder.recordGenerated(
            draftContext,
            CONSOLIDATED_REFERENCE,
            mapOf(UUID.randomUUID() to "SA000012", UUID.randomUUID() to "SA000009"),
            emptyMap(),
            emptyList(),
            ReviewedProductLines.NONE,
        )

        assertEquals(listOf(SaleActivityAction.CONSOLIDATION_GENERATED), succeededRows.map { it.second })
        assertEquals(draftContext, succeededRows.single().first)
        assertEquals(mapOf(SaleActivityDetail.CONSOLIDATED_SALES to "SA000009, SA000012"), succeededRows.single().third)
    }

    @Test
    fun `a source line the merge dropped is recorded on its source sale as left out of the new sale`() {
        val sourceSaleId = UUID.randomUUID()
        val draftContext = SaleActivityContext(UUID.randomUUID(), 5L, setOf(UUID.randomUUID()))

        consolidationActivityRecorder.recordGenerated(
            draftContext,
            CONSOLIDATED_REFERENCE,
            mapOf(sourceSaleId to "SA000001"),
            mapOf(sourceSaleId to listOf(saleLineDto(UUID.randomUUID(), "1"))),
            emptyList(),
            ReviewedProductLines.NONE,
        )

        val sourceRow = succeededRows.single { it.second == SaleActivityAction.LINE_REMOVED }
        assertEquals(setOf(sourceSaleId), sourceRow.first.saleIds)
        assertEquals(draftContext.sessionId, sourceRow.first.sessionId)
        assertEquals(
            mapOf(
                SaleActivityDetail.PRODUCT to "Product",
                SaleActivityDetail.QUANTITY to "1 Pieces",
                SaleActivityDetail.LEFT_OUT_OF to CONSOLIDATED_REFERENCE,
            ),
            sourceRow.third,
        )
    }

    @Test
    fun `a source line carried over unchanged is recorded as moved to the new sale with no total`() {
        val sourceSaleId = UUID.randomUUID()
        val productId = UUID.randomUUID()

        consolidationActivityRecorder.recordGenerated(
            SaleActivityContext(UUID.randomUUID(), 5L, setOf(UUID.randomUUID())),
            CONSOLIDATED_REFERENCE,
            mapOf(sourceSaleId to "SA000001"),
            mapOf(sourceSaleId to listOf(saleLineDto(productId, "2"))),
            listOf(sessionLine(productId, "2")),
            ReviewedProductLines.NONE,
        )

        val sourceRow = succeededRows.single {
            it.second == SaleActivityAction.LINE_CONSOLIDATED && it.first.saleIds == setOf(sourceSaleId)
        }
        assertEquals(
            mapOf(
                SaleActivityDetail.PRODUCT to "Product",
                SaleActivityDetail.QUANTITY to "2 Pieces",
                SaleActivityDetail.MOVED_TO to CONSOLIDATED_REFERENCE,
            ),
            sourceRow.third,
        )
    }

    @Test
    fun `a source line combined with another sale names that sale and the total on both source sales`() {
        val firstSourceSaleId = UUID.randomUUID()
        val secondSourceSaleId = UUID.randomUUID()
        val productId = UUID.randomUUID()

        consolidationActivityRecorder.recordGenerated(
            SaleActivityContext(UUID.randomUUID(), 5L, setOf(UUID.randomUUID())),
            CONSOLIDATED_REFERENCE,
            mapOf(firstSourceSaleId to "SA000001", secondSourceSaleId to "SA000002"),
            mapOf(
                firstSourceSaleId to listOf(saleLineDto(productId, "2")),
                secondSourceSaleId to listOf(saleLineDto(productId, "1")),
            ),
            listOf(sessionLine(productId, "3")),
            ReviewedProductLines.NONE,
        )

        val firstSourceRow = succeededRows.single { it.first.saleIds == setOf(firstSourceSaleId) }
        assertEquals(SaleActivityAction.LINE_CONSOLIDATED, firstSourceRow.second)
        assertEquals(
            mapOf(
                SaleActivityDetail.PRODUCT to "Product",
                SaleActivityDetail.QUANTITY to "2 Pieces",
                SaleActivityDetail.MOVED_TO to CONSOLIDATED_REFERENCE,
                SaleActivityDetail.COMBINED_WITH to "1 Pieces from SA000002",
                SaleActivityDetail.TOTAL to "3 Pieces",
            ),
            firstSourceRow.third,
        )
        val secondSourceRow = succeededRows.single { it.first.saleIds == setOf(secondSourceSaleId) }
        assertEquals("2 Pieces from SA000001", secondSourceRow.third?.get(SaleActivityDetail.COMBINED_WITH))
    }

    @Test
    fun `every product on the new sale is recorded once, with its distribution when it was combined`() {
        val combinedProductId = UUID.randomUUID()
        val singleProductId = UUID.randomUUID()
        val draftSaleId = UUID.randomUUID()
        val firstSourceSaleId = UUID.randomUUID()
        val secondSourceSaleId = UUID.randomUUID()

        consolidationActivityRecorder.recordGenerated(
            SaleActivityContext(UUID.randomUUID(), 5L, setOf(draftSaleId)),
            CONSOLIDATED_REFERENCE,
            mapOf(firstSourceSaleId to "SA000001", secondSourceSaleId to "SA000002"),
            mapOf(
                firstSourceSaleId to listOf(saleLineDto(combinedProductId, "1"), saleLineDto(singleProductId, "4")),
                secondSourceSaleId to listOf(saleLineDto(combinedProductId, "2")),
            ),
            listOf(sessionLine(combinedProductId, "3"), sessionLine(singleProductId, "4")),
            ReviewedProductLines.NONE,
        )

        val draftLineRows = succeededRows
            .filter { it.first.saleIds == setOf(draftSaleId) }
            .filter { it.second == SaleActivityAction.LINE_CONSOLIDATED }
        assertEquals(
            listOf(
                mapOf(
                    SaleActivityDetail.PRODUCT to "Product",
                    SaleActivityDetail.DISTRIBUTION to "1 Pieces (SA000001) + 2 Pieces (SA000002) = 3 Pieces",
                ),
                mapOf(SaleActivityDetail.PRODUCT to "Product", SaleActivityDetail.QUANTITY to "4 Pieces"),
            ),
            draftLineRows.map { it.third },
        )
    }

    @Test
    fun `a reviewed source line taken off the form is left out though the same product survives from another sale`() {
        val removedSourceSaleId = UUID.randomUUID()
        val keptSourceSaleId = UUID.randomUUID()
        val draftSaleId = UUID.randomUUID()
        val productId = UUID.randomUUID()
        val reviewedProductLines = ReviewedProductLines(
            locationProductIds = setOf(productId),
            saleLines = listOf(sessionLine(productId, "5")),
            saleAdjustments = emptyList(),
            sourceSaleReferencesOnFormByLocationProductId = mapOf(productId to setOf("SA000002")),
        )

        consolidationActivityRecorder.recordGenerated(
            SaleActivityContext(UUID.randomUUID(), 5L, setOf(draftSaleId)),
            CONSOLIDATED_REFERENCE,
            mapOf(removedSourceSaleId to "SA000001", keptSourceSaleId to "SA000002"),
            mapOf(
                removedSourceSaleId to listOf(saleLineDto(productId, "6")),
                keptSourceSaleId to listOf(saleLineDto(productId, "5")),
            ),
            listOf(sessionLine(productId, "5")),
            reviewedProductLines,
        )

        val removedSourceRow = succeededRows.single { it.first.saleIds == setOf(removedSourceSaleId) }
        assertEquals(SaleActivityAction.LINE_REMOVED, removedSourceRow.second)
        assertEquals(CONSOLIDATED_REFERENCE, removedSourceRow.third?.get(SaleActivityDetail.LEFT_OUT_OF))
        val keptSourceRow = succeededRows.single { it.first.saleIds == setOf(keptSourceSaleId) }
        assertEquals(
            mapOf(
                SaleActivityDetail.PRODUCT to "Product",
                SaleActivityDetail.QUANTITY to "5 Pieces",
                SaleActivityDetail.MOVED_TO to CONSOLIDATED_REFERENCE,
            ),
            keptSourceRow.third,
        )
        val draftLineRow = succeededRows.single {
            it.first.saleIds == setOf(draftSaleId) && it.second == SaleActivityAction.LINE_CONSOLIDATED
        }
        assertEquals(
            mapOf(SaleActivityDetail.PRODUCT to "Product", SaleActivityDetail.QUANTITY to "5 Pieces"),
            draftLineRow.third,
        )
    }

    private fun saleLineDto(locationProductId: UUID, quantity: String) = SaleLineDto(
        id = UUID.randomUUID(),
        locationProductId = locationProductId,
        productLabel = "Product",
        productPrintLabel = "Product",
        userProvidedQuantity = BigDecimal(quantity),
        unitId = UUID.randomUUID(),
        baseUnitId = UUID.randomUUID(),
        storageUnitsPerUserProvidedUnit = 1L,
        lineTotal = BigDecimal.ZERO,
        defaultSalePrice = BigDecimal.ZERO,
    )

    private fun sessionLine(locationProductId: UUID, quantity: String) = SaleSessionLine(
        identity = SessionIdentity.mintFreshIdentity(),
        locationProductId = locationProductId,
        productLabel = "Product",
        productPrintLabel = "Product",
        userProvidedQuantity = BigDecimal(quantity),
        unitId = UUID.randomUUID(),
        baseUnitId = UUID.randomUUID(),
        storageUnitsPerUserProvidedUnit = 1L,
        lineTotal = BigDecimal.ZERO,
        defaultSalePrice = BigDecimal.ZERO,
    )

    private companion object {
        const val CONSOLIDATED_REFERENCE = "SA000099"
    }
}
