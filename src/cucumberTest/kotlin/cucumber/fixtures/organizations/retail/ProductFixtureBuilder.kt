package app.myliberty.easy_records.cucumber.fixtures.organizations.retail

import app.myliberty.easy_records.cucumber.fixtures.FixtureBuilder
import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.DtoConverter
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.OrganizationRetailKey
import app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductInsertDto
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ProductFixtureBuilder(
  injectContext: InjectContext,
  apiClient: ApiClient,
  private val dtoConverter: DtoConverter,
) : FixtureBuilder<OrganizationProductInsertDto>(injectContext, apiClient) {

  override val endpoint = "/secured/products"

  override fun defaultDto() = OrganizationProductInsertDto(
    productName = "Test Product",
    productGroupId = injectContext.get(OrganizationRetailKey.PRODUCT_GROUP),
    baseUnitId = injectContext.get(OrganizationRetailKey.UNIT_VALUE),
  )

  fun createNamed(name: String): UUID = create(defaultDto().copy(productName = name))

  fun createNamedWithBaseUnit(name: String, baseUnitId: UUID): UUID =
    create(defaultDto().copy(productName = name, baseUnitId = baseUnitId))

  override fun fromRow(row: Map<String, String>) =
    dtoConverter.fromRow(row, defaultDto(), OrganizationProductInsertDto::class.java)
}
