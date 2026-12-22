package app.myliberty.easy_records.util.model

import jakarta.persistence.Column
import jakarta.persistence.MappedSuperclass
import app.myliberty.easy_records.util.business.DateTimes
import java.time.LocalDate

@MappedSuperclass
abstract class ExpirableDateAssignmentEntity(
    @Column(name = "start_date", nullable = false)
    var startDate: LocalDate,

    @Column(name = "end_date")
    var endDate: LocalDate? = null

) : HasReferenceEntity() {

    fun isActive(): Boolean = isInForceOn(DateTimes.Local.Now.organization())

    fun isInForceOn(date: LocalDate): Boolean {
        val lastDay = endDate
        return !startDate.isAfter(date) && (lastDay == null || !lastDay.isBefore(date))
    }
}
