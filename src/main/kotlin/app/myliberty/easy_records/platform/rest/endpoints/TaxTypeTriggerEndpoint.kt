package app.myliberty.easy_records.platform.rest.endpoints

import app.myliberty.easy_records.platform.business.tax_type_trigger.api.TaxTypeTriggerInsertDto
import app.myliberty.easy_records.platform.business.tax_type_trigger.api.TaxTypeTriggerResponseDto
import app.myliberty.easy_records.platform.business.tax_type_trigger.api.TaxTypeTriggerService
import app.myliberty.easy_records.platform.business.tax_type_trigger.api.TaxTypeTriggerUpdateDto
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("secured/tax-type-triggers")
@PreAuthorize("@esrPermissions.isPlatformAdmin()")
class TaxTypeTriggerEndpoint(private val taxTypeTriggerService: TaxTypeTriggerService) {

    @GetMapping
    fun getAll(@RequestParam(required = false) taxTypeId: UUID?): List<TaxTypeTriggerResponseDto> =
        taxTypeTriggerService.getAll(taxTypeId)

    @PostMapping
    fun create(@RequestBody insertDto: TaxTypeTriggerInsertDto): TaxTypeTriggerResponseDto =
        taxTypeTriggerService.create(insertDto)

    @PutMapping
    fun update(@RequestBody updateDto: TaxTypeTriggerUpdateDto): TaxTypeTriggerResponseDto =
        taxTypeTriggerService.update(updateDto)
}
