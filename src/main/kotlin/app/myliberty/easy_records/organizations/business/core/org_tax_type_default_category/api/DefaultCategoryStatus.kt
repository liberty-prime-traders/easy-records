package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import java.time.LocalDate

enum class DefaultCategoryStatus {
    FUTURE,
    CURRENT,
    ENDED;

    companion object {
        fun of(startDate: LocalDate, endDate: LocalDate?, today: LocalDate): DefaultCategoryStatus = when {
            startDate.isAfter(today) -> FUTURE
            endDate != null && endDate.isBefore(today) -> ENDED
            else -> CURRENT
        }
    }
}
