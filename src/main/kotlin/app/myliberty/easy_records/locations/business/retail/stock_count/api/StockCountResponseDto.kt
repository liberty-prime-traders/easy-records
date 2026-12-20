package app.myliberty.easy_records.locations.business.retail.stock_count.api

import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

data class StockCountResponseDto(
    val id: UUID,
    val referenceNumber: String,
    val status: StockCountStatus,
    val countDate: LocalDate,
    val blind: Boolean,
    val countType: StockCountType?,
    val startedOn: OffsetDateTime?,
    val startedBy: String?,
    val reviewedOn: OffsetDateTime?,
    val closedOn: OffsetDateTime?,
    val lineCount: Int,
    val countedLineCount: Int,
    val uncountedZeroStockLineCount: Int,
    val uncountedHasStockLineCount: Int,
    val varianceStorageQuantity: BigDecimal?,
    val varianceLineCount: Int?,
    val lines: List<StockCountLineResponseDto>
)
