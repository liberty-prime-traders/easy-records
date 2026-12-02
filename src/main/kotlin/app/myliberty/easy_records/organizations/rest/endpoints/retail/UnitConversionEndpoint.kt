package app.myliberty.easy_records.organizations.rest.endpoints.retail

import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.ConversionTargetDto
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.UnitConversionGraphFacade
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@RequiresModule(Module.INVENTORY_MANAGEMENT)
@RestController
@RequestMapping("secured/unit-conversions")
class UnitConversionEndpoint(private val unitConversionGraphFacade: UnitConversionGraphFacade) {

    @GetMapping("graph")
    fun getGraph(): Map<UUID, Map<UUID, ConversionTargetDto>> = unitConversionGraphFacade.getOrLoad().getFullGraph()
}
