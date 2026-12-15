package app.myliberty.easy_records.locations.rest.endpoints.retail

import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockBulkLineDto
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockBulkService
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockLineDto
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockResponseDto
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockService
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.OpeningStockRevisionInitiator
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.OpeningStockRevisionPreviewDto
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.OpeningStockRevisionPreviewer
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.OpeningStockRevisionRequest
import app.myliberty.easy_records.util.annotations.AllowDuringStockCount
import app.myliberty.easy_records.util.annotations.FreezeStockWrites
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@FreezeStockWrites
@RequiresModule(Module.INVENTORY_MANAGEMENT)
@RestController
@RequestMapping("secured/opening-stock")
class OpeningStockEndpoint(
    private val openingStockService: OpeningStockService,
    private val openingStockBulkService: OpeningStockBulkService,
    private val openingStockRevisionPreviewer: OpeningStockRevisionPreviewer,
    private val openingStockRevisionInitiator: OpeningStockRevisionInitiator
) {

    @PostMapping
    fun declareInitialStock(@RequestBody lines: List<OpeningStockLineDto>): List<OpeningStockResponseDto> =
        openingStockService.declareInitialStock(lines)

    @PostMapping("bulk")
    fun bulkDeclareInitialStock(@RequestBody openingStockBulkLineDtos: List<OpeningStockBulkLineDto>): List<OpeningStockResponseDto> =
        openingStockBulkService.bulkDeclareInitialStock(openingStockBulkLineDtos)

    @PostMapping("revisions/preview")
    @AllowDuringStockCount
    fun previewRevision(
        @RequestBody openingStockRevisionRequest: OpeningStockRevisionRequest
    ): OpeningStockRevisionPreviewDto = openingStockRevisionPreviewer.preview(openingStockRevisionRequest)

    @PostMapping("revisions")
    fun revise(@RequestBody openingStockRevisionRequest: OpeningStockRevisionRequest): OpeningStockResponseDto =
        openingStockRevisionInitiator.initiateOpeningStockRevision(openingStockRevisionRequest)

    @GetMapping
    fun getAll(): List<OpeningStockResponseDto> =
        openingStockService.getAll()
}
