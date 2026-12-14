package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.http.HttpStatus
import java.util.UUID

class SaleFailure(
    val code: SaleFailureCode,
    message: String,
    val saleIds: Set<UUID> = emptySet(),
    val action: SaleActivityAction? = null,
    statusCode: HttpStatus = HttpStatus.BAD_REQUEST,
    payload: Any? = null,
) : LibertyGenericException(message, payload, statusCode) {

    fun withActionIfUnset(saleActivityAction: SaleActivityAction): SaleFailure =
        if (action != null) {
            this
        } else {
            SaleFailure(code, message, saleIds, saleActivityAction, HttpStatus.valueOf(statusCode.value()), payload)
        }
}
