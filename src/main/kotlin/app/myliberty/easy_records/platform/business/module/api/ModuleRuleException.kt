package app.myliberty.easy_records.platform.business.module.api

import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.http.HttpStatus

class ModuleRuleException(message: String) : LibertyGenericException(message, statusCode = HttpStatus.CONFLICT)
