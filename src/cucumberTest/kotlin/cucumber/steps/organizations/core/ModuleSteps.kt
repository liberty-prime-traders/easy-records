package app.myliberty.easy_records.cucumber.steps.organizations.core

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cucumber.support.initialization.ModuleStateSeeder
import io.cucumber.java.en.Given

class ModuleSteps(private val moduleStateSeeder: ModuleStateSeeder) {

  @Given("the module {word} is active")
  fun activateOrganizationModule(moduleName: String) {
    moduleStateSeeder.activateOrganizationModule(Module.valueOf(moduleName))
  }

  @Given("the location module {word} is inactive at every location")
  fun deactivateLocationModuleAtEveryLocation(moduleName: String) {
    moduleStateSeeder.deactivateLocationModuleAtEveryLocation(Module.valueOf(moduleName))
  }
}
