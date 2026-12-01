package app.myliberty.easy_records.platform.business.organization.api

import app.myliberty.easy_records.util.enums.HasCode

enum class OrganizationBusinessType(override val code: String) : HasCode {
    RETAIL("RETL"),
    RENTAL("RNTL")
}
