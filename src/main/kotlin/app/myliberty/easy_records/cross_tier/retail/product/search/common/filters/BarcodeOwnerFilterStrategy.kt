package app.myliberty.easy_records.cross_tier.retail.product.search.common.filters

import app.myliberty.easy_records.cross_tier.retail.product.search.common.ParameterNames.BARCODE_OWNING_ORG_PRODUCT_IDS
import app.myliberty.easy_records.util.queries.FilterStrategy
import app.myliberty.easy_records.util.queries.QueryBuilderContext
import java.util.UUID

class BarcodeOwnerFilterStrategy(
  private val barcodeOwningOrgProductIds: Set<UUID>?,
  private val orgProductIdColumn: String
) : FilterStrategy {

  override fun apply(context: QueryBuilderContext) {
    barcodeOwningOrgProductIds ?: return
    context.whereClauses.add("$orgProductIdColumn = ANY(:$BARCODE_OWNING_ORG_PRODUCT_IDS)")
    context.params[BARCODE_OWNING_ORG_PRODUCT_IDS] = barcodeOwningOrgProductIds.toTypedArray()
  }
}
