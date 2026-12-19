package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import app.myliberty.easy_records.util.enums.HasCode

sealed interface SaleFailureCode : HasCode {

    enum class Unexpected(override val code: String) : SaleFailureCode {
        UNEXPECTED("UNEXP"),
    }

    enum class Request(override val code: String) : SaleFailureCode {
        INVALID_BODY("REQ01"),
    }

    enum class Session(override val code: String) : SaleFailureCode {
        NOT_FOUND("SES01"),
        NOT_PENDING_CONSOLIDATION("SES02"),
        MISSING_SALE_ID("SES03"),
        INCONSISTENT_CONSOLIDATION_DATA("SES04"),
        CONSOLIDATION_HAS_SALE_DATA("SES05"),
        IDENTITY_INVALID("SES06"),
        START_WITHOUT_SOURCE("SES07"),
        EDIT_AND_COPY("SES08"),
        ACTION_NOT_ALLOWED("SES09"),
        BUSY("SES10"),
        STORE_NOT_UPDATED("SES11"),
    }

    enum class Line(override val code: String) : SaleFailureCode {
        LINE_NO_LONGER_EXISTS("LIN01"),
        LINE_NOT_FOUND("LIN02"),
        NO_COST_RECORD("LIN03"),
        NEGATIVE_COST("LIN04"),
        NOT_ON_SESSION("LIN05"),
        DUPLICATE_PRODUCT("LIN06"),
        UPDATE_NOT_IN_SESSION("LIN07"),
        NO_DEFAULT_PRICE("LIN08"),
        REMOVED_NOT_ON_SESSION("LIN09"),
        BARCODE_INVALID("LIN10"),
        BARCODE_NOT_REGISTERED("LIN11"),
        BARCODE_PRODUCT_NOT_AT_LOCATION("LIN12"),
    }

    enum class Adjustment(override val code: String) : SaleFailureCode {
        ORDER_LEVEL_NOT_ALLOWED("ADJ01"),
        OVERRIDE_WITH_OTHER_ADJUSTMENT("ADJ02"),
        PRICE_OVERRIDE_REASON("ADJ03"),
        LINE_NOT_ON_SALE("ADJ04"),
        ORDER_LEVEL_EXCEEDS_SUBTOTAL("ADJ05"),
        LINE_DISCOUNTS_EXCEED_TOTAL("ADJ06"),
        BOTH_DIRECTIONS("ADJ07"),
        NOT_ON_SESSION("ADJ08"),
    }

    enum class Payment(override val code: String) : SaleFailureCode {
        SALE_NOT_PAYABLE("PAY01"),
        WALK_IN_NOT_COVERED("PAY02"),
        NOT_ON_SESSION("PAY03"),
        VOID_REASON_REQUIRED("PAY04"),
        EXCEEDS_SALE_TOTAL("PAY05"),
        EXCEEDS_BALANCE("PAY06"),
        ALREADY_VOIDED("PAY07"),
        VOID_ON_VOIDED_SALE("PAY08"),
        DRAFT_NOT_PAYABLE("PAY09"),
        VOIDED_SALE_NOT_PAYABLE("PAY10"),
        DISCARDED_SALE_NOT_PAYABLE("PAY11"),
        SALE_ID_REQUIRED("PAY12"),
        DUPLICATE_VOID_SELECTION("PAY13"),
        VOID_PAYMENT_MISSING("PAY14"),
        PAYMENT_METHOD_NOT_ACCEPTED_AT_POINT_OF_SALE("PAY15"),
    }

    enum class PaymentIntent(override val code: String) : SaleFailureCode {
        INVALID_TRANSITION("PIN01"),
    }

    enum class Header(override val code: String) : SaleFailureCode {
        CONTACT_CANNOT_BE_CLEARED("HDR01"),
        CONTACT_LOCKED_BY_PAYMENTS("HDR02"),
    }

    enum class Sale(override val code: String) : SaleFailureCode {
        PRE_ALLOCATED_ON_EXISTING_SALE("SAL01"),
        PRE_ALLOCATED_ON_CONFIRM("SAL02"),
        DATE_SOLD_IN_FUTURE("SAL03"),
        ALREADY_VOIDED("SAL04"),
        DISCARDED_CANNOT_VOID("SAL05"),
        ACTIVE_PAYMENTS_BLOCK_VOID("SAL06"),
        TAX_FINALIZATION_PENDING("SAL07"),
        INSUFFICIENT_STOCK("SAL08"),
        SALE_NO_LONGER_EXISTS("SAL09"),
        NOT_A_DRAFT("SAL10"),
        EXPECTED_VERSION_MISSING("SAL11"),
        MODIFIED_SINCE_OPENED("SAL12"),
        VOID_RECORD_MISSING("SAL13"),
        CONFIRMED_NOT_COPYABLE("SAL18"),
        NO_LINES("SAL19"),
        NO_OPEN_FISCAL_PERIOD("SAL20"),
    }

    enum class Consolidation(override val code: String) : SaleFailureCode {
        SELECTION_SIZE("CON01"),
        MIXED_CONTACTS("CON02"),
        SALE_NOT_CONSOLIDATABLE("CON03"),
        WALK_IN_SALE("CON04"),
        PRODUCTS_NOT_COMBINABLE_RELOAD("CON05"),
        SALE_CHANGED_AFTER_SELECTION("CON06"),
        PRODUCTS_NOT_COMBINABLE_FIX("CON07"),
        ORDER_LEVEL_NOT_EXACT("CON08"),
    }
}
