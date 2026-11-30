package app.myliberty.easy_records.locations.business.retail.sale_activity.api

data class SucceededSaleActivity(
    val context: SaleActivityContext,
    val action: SaleActivityAction,
    val details: Map<SaleActivityDetail, Any?>? = null,
)
