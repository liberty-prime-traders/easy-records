package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import app.myliberty.easy_records.util.enums.HasCode

sealed interface PurchaseFailureCode : HasCode {

  enum class Session(override val code: String) : PurchaseFailureCode {
    NOT_FOUND("SES01"),
    BUSY("SES02"),
    STORE_NOT_UPDATED("SES03"),
    LOCATION_MISMATCH("SES04"),
    NOT_MUTABLE("SES05"),
  }

  enum class Purchase(override val code: String) : PurchaseFailureCode {
    ALREADY_ORDERED("PUR01"),
    CHANGED_OUTSIDE("PUR02"),
    NOT_FOUND("PUR03"),
    NOT_A_DRAFT("PUR04"),
    NOT_LINKED("PUR05"),
    NOT_PERSISTED("PUR06"),
    AMBIGUOUS_RECOVERY("PUR07"),
  }

  enum class Line(override val code: String) : PurchaseFailureCode {
    NO_LINES("LIN01"),
    COST_NOT_POSITIVE("LIN02"),
    DUPLICATE_PRODUCT("LIN03"),
    UPDATE_NOT_FOUND("LIN04"),
    REMOVE_NOT_FOUND("LIN05"),
    MISSING_SAVED_LINE("LIN06"),
    MISSING_LINE_ID("LIN07"),
    PRODUCT_UNAVAILABLE("LIN08"),
  }

  enum class Request(override val code: String) : PurchaseFailureCode {
    INVALID_START("REQ01"),
    REFUSED("REQ02"),
    IDENTITY_INVALID("REQ03"),
    INVALID_BODY("REQ04"),
  }

  enum class Unexpected(override val code: String) : PurchaseFailureCode {
    UNEXPECTED("UNEXP"),
  }
}
