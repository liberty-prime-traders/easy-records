package app.myliberty.easy_records.locations.business.retail.sale_activity.api

fun changeDetails(before: Any?, after: Any?): Map<SaleActivityDetail, Any?> =
    mapOf(SaleActivityDetail.BEFORE to before?.toString(), SaleActivityDetail.AFTER to after?.toString())
