package app.myliberty.easy_records.organizations.business.retail.product.search.filter_strategies

import app.myliberty.easy_records.cross_tier.retail.product.search.common.filters.BarcodeOwnerFilterStrategy
import app.myliberty.easy_records.util.queries.QueryBuilderContext
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BarcodeOwnerFilterStrategyTest {

  @Test
  fun `keeps only the products owning a searched barcode, on the given column`() {
    val barcodeOwningOrgProductId = UUID.randomUUID()
    val context = QueryBuilderContext()

    BarcodeOwnerFilterStrategy(setOf(barcodeOwningOrgProductId), "p.product_id").apply(context)

    assertEquals(listOf("p.product_id = ANY(:barcodeOwningOrgProductIds)"), context.whereClauses)
    assertEquals(listOf(barcodeOwningOrgProductId), (context.params["barcodeOwningOrgProductIds"] as Array<*>).toList())
  }

  @Test
  fun `barcodes owned by no product match nothing`() {
    val context = QueryBuilderContext()

    BarcodeOwnerFilterStrategy(emptySet(), "p.id").apply(context)

    assertEquals(listOf("p.id = ANY(:barcodeOwningOrgProductIds)"), context.whereClauses)
    assertEquals(emptyList<UUID>(), (context.params["barcodeOwningOrgProductIds"] as Array<*>).toList())
  }

  @Test
  fun `no barcode search adds no filter`() {
    val context = QueryBuilderContext()

    BarcodeOwnerFilterStrategy(null, "p.id").apply(context)

    assertTrue(context.whereClauses.isEmpty())
  }
}
