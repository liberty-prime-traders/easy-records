package app.myliberty.easy_records.locations.business.retail.stock_count.api

import app.myliberty.easy_records.util.enums.HasCode

enum class StockCountStatus(override val code: String) : HasCode {
    DRAFT("DFT"), OPEN("OPN"), REVIEW("REV"), CLOSING("CLOS"), CLOSED("CLD")
}
