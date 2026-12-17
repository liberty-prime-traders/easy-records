package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class RecordsPurchaseActivity(
    val defaultAction: PurchaseActivityAction,
)
