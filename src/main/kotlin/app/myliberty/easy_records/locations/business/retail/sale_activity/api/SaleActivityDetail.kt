package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetailLayout.BLOCK
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetailLayout.INLINE

// Declaration order is display order. The key is what the details column stores, so never rename one.
enum class SaleActivityDetail(val key: String, val layout: SaleActivityDetailLayout) {
    CONSOLIDATING("consolidating", INLINE),
    CONSOLIDATED_SALES("consolidatedSales", INLINE),
    PRODUCT("product", INLINE),
    QUANTITY("quantity", INLINE),
    BEFORE("before", INLINE),
    AFTER("after", INLINE),
    MOVED_TO("movedTo", INLINE),
    LEFT_OUT_OF("leftOutOf", INLINE),
    TOTAL("total", INLINE),
    PAYMENT_METHOD("paymentMethod", INLINE),
    AMOUNT("amount", INLINE),
    ADJUSTMENT_REASON_ID("adjustmentReasonId", INLINE),
    ADJUSTMENT_REASON("adjustmentReason", INLINE),
    LINE_SCOPED("lineScoped", INLINE),
    CHANGED("changed", INLINE),
    COMBINED_WITH("combinedWith", BLOCK),
    DISTRIBUTION("distribution", BLOCK),
    REASON("reason", BLOCK),
    BACKFILLED("backfilled", INLINE);

    companion object {
        private val BY_KEY = entries.associateBy { it.key }

        fun fromKey(key: String): SaleActivityDetail? = BY_KEY[key]
    }
}

enum class SaleActivityDetailLayout { INLINE, BLOCK }

data class SaleActivityDetailEntry(
    val key: String,
    val value: Any?,
    val layout: SaleActivityDetailLayout,
)
