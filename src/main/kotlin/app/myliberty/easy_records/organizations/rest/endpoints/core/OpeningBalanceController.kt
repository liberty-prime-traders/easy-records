package app.myliberty.easy_records.organizations.rest.endpoints.core

import app.myliberty.easy_records.organizations.business.core.opening_balance.api.OpeningBalanceRevisionDto
import app.myliberty.easy_records.organizations.business.core.opening_balance.api.OpeningBalanceService
import app.myliberty.easy_records.organizations.business.core.opening_balance.api.OpeningBalanceUpsertDto
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@RequiresModule(Module.ACCOUNTING)
@RestController
@RequestMapping("secured/opening-balances")
class OpeningBalanceController(
    private val openingBalanceService: OpeningBalanceService
) {

    @PostMapping
    fun upsert(@RequestBody openingBalanceUpsertDto: OpeningBalanceUpsertDto) =
        openingBalanceService.upsert(openingBalanceUpsertDto)

    @GetMapping("history")
    fun getHistory(@RequestParam accountCode: String): List<OpeningBalanceRevisionDto> =
        openingBalanceService.getHistory(accountCode)
}
