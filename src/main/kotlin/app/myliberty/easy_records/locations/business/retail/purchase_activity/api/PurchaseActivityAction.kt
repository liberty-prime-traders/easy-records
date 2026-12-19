package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import app.myliberty.easy_records.util.enums.HasCode

enum class PurchaseActivityAction(override val code: String) : HasCode {
    PURCHASE_STARTED("PSTR"),
    PURCHASE_OPENED("POPN"),
    PURCHASE_COPIED("PCPY"),
    SESSION_ABANDONED("PABN"),
    DRAFT_SAVED("DRFT"),
    PURCHASE_ORDERED("PORD"),
    HEADER_UPDATED("HDRU"),
    LINE_ADDED("LADD"),
    LINE_UPDATED("LUPD"),
    LINE_REMOVED("LRMV"),
}
