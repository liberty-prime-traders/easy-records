package app.myliberty.easy_records.locations.business.retail.sale_activity.api

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class RecordsSaleActivity(
    val defaultAction: SaleActivityAction,
)
