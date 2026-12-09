package app.myliberty.easy_records.locations.business.retail.stock_adjustment.api

import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.StockDirection
import jakarta.persistence.Converter
import app.myliberty.easy_records.util.enums.EnumConverter

@Converter
class StockAdjustmentDirectionConverter :
    EnumConverter<StockDirection>(StockDirection::class.java)
