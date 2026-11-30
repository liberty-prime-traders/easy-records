package app.myliberty.easy_records.cucumber.fixtures.organizations.retail.unit

import app.myliberty.easy_records.cucumber.fixtures.FixtureBuilder
import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.OrganizationRetailKey
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueInsertDto
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class UnitValueFixtureBuilder(
  injectContext: InjectContext,
  apiClient: ApiClient
) : FixtureBuilder<UnitValueInsertDto>(injectContext, apiClient) {

  override val endpoint = "/secured/unitvalues"

  // Based on the root of the latest unit group, because every unit outside Miscellaneous needs a base unit.
  override fun defaultDto() = UnitValueInsertDto(
    name = "Test Unit",
    code = "TU",
    unitGroupId = injectContext.get(OrganizationRetailKey.UNIT_GROUP),
    baseUnit = injectContext.get(OrganizationRetailKey.ROOT_UNIT),
    unitsOfBasePerUnit = 12
  )

  fun createNamed(name: String, code: String): UUID = create(defaultDto().copy(name = name, code = code))
}
