package app.myliberty.easy_records.locations.business.retail.location_product.api

import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductCache
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductEntity
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductEnricher
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductMapper
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductRepository
import app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductDataFetcher
import app.myliberty.easy_records.organizations.business.retail.product.api.ProductStatus
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.UnitConversionGraphFacade
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import java.util.UUID

class LocationProductServiceGuardAllActiveTest {

  private val products = mutableListOf<LocationProductEntity>()
  private val locationProductRepository = mock(LocationProductRepository::class.java) { invocation ->
    when (invocation.method.name) {
      "findAllById" -> products.toList()
      else -> null
    }
  }
  private val locationProductService = LocationProductService(
    locationProductRepository,
    mock(LocationProductCache::class.java),
    mock(LocationProductMapper::class.java),
    mock(LocationProductEnricher::class.java),
    mock(OrganizationProductDataFetcher::class.java),
    mock(UnitConversionGraphFacade::class.java),
  )

  @Test
  fun `an active product passes the guard`() {
    val product = product(status = ProductStatus.ACTIVE)
    products.add(product)

    assertDoesNotThrow { locationProductService.guardAllActive(listOf(product.requiredId())) }
  }

  @Test
  fun `a missing product is refused with a message naming the next step`() {
    val refusal = assertThrows(LibertyGenericException::class.java) {
      locationProductService.guardAllActive(listOf(UUID.randomUUID()))
    }

    assertEquals(
      "Some selected products are no longer available. Refresh the product list and choose again.",
      refusal.message,
    )
  }

  @Test
  fun `an inactive product is refused with its reference number and name`() {
    val product = product(status = ProductStatus.DISCONTINUED)
    products.add(product)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      locationProductService.guardAllActive(listOf(product.requiredId()))
    }

    assertEquals("Inactive products are not allowed: LP-1/Milk", refusal.message)
  }

  private fun product(status: ProductStatus) = LocationProductEntity(
    orgProductId = UUID.randomUUID(),
    productName = "Milk",
    productGroupName = "Dairy",
    categoryId = UUID.randomUUID(),
    baseUnitId = UUID.randomUUID(),
    status = status,
  ).apply {
    id = UUID.randomUUID()
    referenceNumber = "LP-1"
  }
}
