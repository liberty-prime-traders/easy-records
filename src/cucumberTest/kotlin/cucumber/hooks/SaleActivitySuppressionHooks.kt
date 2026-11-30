package app.myliberty.easy_records.cucumber.hooks

import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityEntity
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityRepository
import io.cucumber.java.After
import io.cucumber.java.Before
import org.mockito.ArgumentMatchers.anyIterable
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.reset

// The recorder writes only through saveAll, so swallowing it leaves sales with no activity while the Envers audit
// tables still record every change. Reads stay real, so the activity table steps see what is really in the database.
class SaleActivitySuppressionHooks(
  private val saleActivityRepository: SaleActivityRepository,
) {

  @Before("@sale-activity-suppressed")
  fun suppressSaleActivitySaves() {
    doAnswer { invocation -> invocation.getArgument<Iterable<SaleActivityEntity>>(0).toList() }
      .`when`(saleActivityRepository)
      .saveAll(anyIterable<SaleActivityEntity>())
  }

  @After("@sale-activity-suppressed")
  fun restoreSaleActivitySaves() {
    reset(saleActivityRepository)
  }
}
