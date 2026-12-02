package app.myliberty.easy_records.organizations.rest.endpoints.retail

import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueFetcher
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueInsertDto
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueResponseDto
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueService
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueUpdateDto
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@RequiresModule(Module.INVENTORY_MANAGEMENT)
@RestController
@RequestMapping("secured/unitvalues")
class UnitValueEndpoint(
    private val unitValueService: UnitValueService,
    private val unitValueFetcher: UnitValueFetcher
) {

    @GetMapping
    fun getForUnitGroup(@RequestParam("unitGroupId") unitGroupId: UUID?): Collection<UnitValueResponseDto> {
        return if (unitGroupId == null) {
            unitValueFetcher.getAllUnitValues()
        } else {
            unitValueFetcher.getUnitValuesForUnitGroup(unitGroupId)
        }
    }

    @PostMapping
    fun createUnitValue(@RequestBody unitValueInsertDto: UnitValueInsertDto): UnitValueResponseDto =
        unitValueService.createUnitValue(unitValueInsertDto)

    @PutMapping
    fun updateUnitValue(@RequestBody unitValueUpdateDto: UnitValueUpdateDto): UnitValueResponseDto =
        unitValueService.updateUnitValue(unitValueUpdateDto)

    @DeleteMapping("{id}")
    fun deleteUnitValue(@PathVariable id: UUID?): ResponseEntity<HttpStatusCode> {
        unitValueService.deleteUnitValue(id)
        return ResponseEntity(HttpStatus.NO_CONTENT)
    }
}
