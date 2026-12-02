package app.myliberty.easy_records.locations.rest.endpoints.core

import app.myliberty.easy_records.locations.business.core.reports.payments.api.PaymentRowDto
import app.myliberty.easy_records.locations.business.core.reports.payments.api.PaymentSearchParameters
import app.myliberty.easy_records.locations.business.core.reports.payments.api.PaymentSearchService
import app.myliberty.easy_records.locations.business.core.reports.payments.api.PaymentSummaryResponseDto
import app.myliberty.easy_records.util.paging.PageRequest
import app.myliberty.easy_records.util.paging.PageResponse
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@RequiresModule(anyOf = [Module.SALES, Module.INVENTORY_MANAGEMENT, Module.RENTAL_MANAGEMENT])
@RestController
@RequestMapping("secured/payments")
class PaymentsReportEndpoint(
    private val paymentSearchService: PaymentSearchService
) {

    @PostMapping("search")
    fun search(
        @RequestBody pageRequest: PageRequest<PaymentSearchParameters, String>
    ): PageResponse<PaymentRowDto, String> {
        return paymentSearchService.search(pageRequest)
    }

    @PostMapping("summary")
    fun searchSummary(@RequestBody paymentSearchParameters: PaymentSearchParameters): PaymentSummaryResponseDto {
        return paymentSearchService.summarize(paymentSearchParameters)
    }
}
