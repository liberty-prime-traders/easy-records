package app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api

import app.myliberty.easy_records.util.enums.HasCode

enum class StockDirection(override val code: String) : HasCode {
    INCREASE("INC"),
    DECREASE("DEC")
}
