package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SucceededSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.changeDetails
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import org.springframework.stereotype.Component

@Component
class SaleSessionLineActivityRecorder(
    private val saleActivityRecorder: SaleActivityRecorder,
    private val quantityBreakdownFactory: QuantityBreakdownFactory,
) {

    fun recordLineChanges(saleSession: SaleSession, effectiveSaleLines: List<SaleSessionLine>) {
        val saleActivityContext = saleSession.activityContextOrNull() ?: return
        val previousLinesByKey = saleSession.saleLines.associateBy { it.identity.key() }
        val breakdownsByBaseUnitId = quantityBreakdownFactory.forBaseUnits(effectiveSaleLines.map { it.baseUnitId })
        val activities = buildList {
            effectiveSaleLines.forEach { effectiveLine ->
                val previousLine = previousLinesByKey[effectiveLine.identity.key()]
                val quantityBreakdown = breakdownsByBaseUnitId.getValue(effectiveLine.baseUnitId)
                val productDetail = mapOf(SaleActivityDetail.PRODUCT to effectiveLine.productPrintLabel)
                val effectiveQuantity = quantityBreakdown.renderUserProvided(effectiveLine.userProvidedQuantity, effectiveLine.unitId)
                if (previousLine == null) {
                    add(
                        SaleActivityAction.LINE_ADDED to
                                productDetail + (SaleActivityDetail.QUANTITY to effectiveQuantity)
                    )
                    return@forEach
                }
                if (previousLine.userProvidedQuantity.compareTo(effectiveLine.userProvidedQuantity) != 0) {
                    val previousQuantity = quantityBreakdown.renderUserProvided(previousLine.userProvidedQuantity, previousLine.unitId)
                    add(
                        SaleActivityAction.LINE_QUANTITY_CHANGED to
                                productDetail + changeDetails(previousQuantity, effectiveQuantity)
                    )
                }
                if (previousLine.unitId != effectiveLine.unitId) {
                    add(
                        SaleActivityAction.LINE_UNIT_CHANGED to
                                productDetail + changeDetails(previousLine.unitId, effectiveLine.unitId)
                    )
                }
            }
            val effectiveLineKeys = effectiveSaleLines.map { it.identity.key() }.toSet()
            previousLinesByKey.filterKeys { !effectiveLineKeys.contains(it) }.values.forEach { removedLine ->
                val removedProductDetail = mapOf(SaleActivityDetail.PRODUCT to removedLine.productPrintLabel)
                add(SaleActivityAction.LINE_REMOVED to removedProductDetail)
            }
        }
        if (activities.isEmpty()) {
            saleActivityRecorder.recordSucceeded(
                saleActivityContext,
                SaleActivityAction.LINE_QUANTITY_CHANGED,
                mapOf(SaleActivityDetail.CHANGED to false),
            )
        }
        saleActivityRecorder.recordSucceededAll(
            activities.map { (saleActivityAction, details) ->
                SucceededSaleActivity(saleActivityContext, saleActivityAction, details)
            }
        )
    }

    fun recordRefusedScans(saleSession: SaleSession, refusedScans: List<RefusedScan>) {
        val saleActivityContext = saleSession.activityContextOrNull() ?: return
        refusedScans.forEach { refusedScan ->
            saleActivityRecorder.recordFailed(
                saleActivityContext,
                SaleActivityAction.LINE_ADDED,
                refusedScan.saleFailureCode,
                refusedScan.refusedBarcodeDto.refusalMessage,
            )
        }
    }

    fun recordLineRestored(saleSession: SaleSession, restoredLine: SaleSessionLine) {
        val saleActivityContext = saleSession.activityContextOrNull() ?: return
        saleActivityRecorder.recordSucceeded(
            saleActivityContext,
            SaleActivityAction.LINE_RESTORED,
            mapOf(SaleActivityDetail.PRODUCT to restoredLine.productPrintLabel),
        )
    }
}
