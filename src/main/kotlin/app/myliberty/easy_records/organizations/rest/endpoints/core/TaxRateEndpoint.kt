package app.myliberty.easy_records.organizations.rest.endpoints.core

import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateInsertDto
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateResponseDto
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateService
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateUpdateDto
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@RequiresModule(Module.TAXES)
@RestController
@RequestMapping("secured/tax-rates")
class TaxRateEndpoint(private val taxRateService: TaxRateService) {

    @GetMapping
    fun getAll(): Collection<TaxRateResponseDto> = taxRateService.getAll()

    @PostMapping
    fun create(@RequestBody dto: TaxRateInsertDto): TaxRateResponseDto =
        taxRateService.create(dto)

    @PutMapping
    fun update(@RequestBody dto: TaxRateUpdateDto): TaxRateResponseDto =
        taxRateService.update(dto)
}
