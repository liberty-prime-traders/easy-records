package app.myliberty.easy_records.platform.rest.endpoints

import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeResponseDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeService
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("secured/tax-types")
@PreAuthorize("@esrPermissions.isPlatformAdmin()")
class TaxTypeEndpoint(private val taxTypeService: TaxTypeService) {

    @GetMapping
    fun getAll(): Collection<TaxTypeResponseDto> = taxTypeService.getAll()
}
