package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.http.HttpStatus

data class ModuleNotGrantedBody(val code: String, val missing: List<String>)

class ModuleNotGrantedException(missing: List<Module>) : LibertyGenericException(
    "Requires ${missing.joinToString { it.label }}",
    payload = ModuleNotGrantedBody(ERROR_CODE, missing.map { it.name }),
    statusCode = HttpStatus.FORBIDDEN,
) {
    companion object {
        const val ERROR_CODE = "MODULE_NOT_GRANTED"
    }
}
