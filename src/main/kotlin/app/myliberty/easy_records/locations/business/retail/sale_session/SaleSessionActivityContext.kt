package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession

fun SaleSession.activityContextOrNull(): SaleActivityContext? {
    val sessionRefOrNull = sessionRef ?: return null
    return SaleActivityContext(
        sessionId = sessionId,
        sessionRef = sessionRefOrNull,
        saleIds = listOfNotNull(saleId).toSet(),
    )
}
