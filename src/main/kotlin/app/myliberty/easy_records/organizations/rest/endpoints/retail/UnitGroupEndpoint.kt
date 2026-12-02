package app.myliberty.easy_records.organizations.rest.endpoints.retail

import app.myliberty.easy_records.organizations.business.retail.unit_bulk_import.api.BulkUnitImportRequestDto
import app.myliberty.easy_records.organizations.business.retail.unit_bulk_import.api.BulkUnitImportService
import app.myliberty.easy_records.organizations.business.retail.unitgroup.api.UnitGroupInsertDto
import app.myliberty.easy_records.organizations.business.retail.unitgroup.api.UnitGroupResponseDto
import app.myliberty.easy_records.organizations.business.retail.unitgroup.api.UnitGroupService
import app.myliberty.easy_records.organizations.business.retail.unitgroup.api.UnitGroupUpdateDto
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@RequiresModule(Module.INVENTORY_MANAGEMENT)
@RestController
@RequestMapping("secured/unitgroups")
class UnitGroupEndpoint(
    private val unitGroupService: UnitGroupService,
    private val bulkUnitImportService: BulkUnitImportService
) {

    @GetMapping
    fun getAllUnitGroups(): Collection<UnitGroupResponseDto> = unitGroupService.getAllUnitGroups()

    @PostMapping
    fun createUnitGroup(@RequestBody unitGroupInsertDto: UnitGroupInsertDto): UnitGroupResponseDto =
        unitGroupService.createUnitGroup(unitGroupInsertDto)

    @PostMapping("bulk")
    fun bulkImport(@RequestBody bulkUnitImportRequestDto: BulkUnitImportRequestDto): Collection<UnitGroupResponseDto> =
        bulkUnitImportService.bulkImport(bulkUnitImportRequestDto)

    @PutMapping
    fun updateUnitGroup(@RequestBody unitGroupUpdateDto: UnitGroupUpdateDto): UnitGroupResponseDto =
        unitGroupService.updateUnitGroup(unitGroupUpdateDto)

    @DeleteMapping("{id}")
    fun deleteUnitGroup(@PathVariable id: UUID): ResponseEntity<HttpStatus> {
        unitGroupService.deleteUnitGroup(id)
        return ResponseEntity(HttpStatus.NO_CONTENT)
    }
}
