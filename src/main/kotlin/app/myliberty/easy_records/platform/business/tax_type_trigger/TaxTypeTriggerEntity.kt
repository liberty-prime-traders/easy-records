package app.myliberty.easy_records.platform.business.tax_type_trigger

import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import app.myliberty.easy_records.util.annotations.HasReference
import app.myliberty.easy_records.util.model.ExpirableDateAssignmentEntity
import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.model.TableNames
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Table
import org.hibernate.envers.Audited
import java.time.LocalDate
import java.util.UUID

@Audited
@Entity
@Table(name = TableNames.TAX_TYPE_TRIGGER)
@HasReference(tableName = TableName.TAX_TYPE_TRIGGER)
class TaxTypeTriggerEntity(

    @Column(name = "tax_type_id", nullable = false, updatable = false)
    var taxTypeId: UUID,

    @Convert(converter = TaxTriggerConverter::class)
    @Column(name = "trigger", length = 5, nullable = false, updatable = false)
    var trigger: TaxTrigger,

    @Column(name = "paid_by", length = 5, updatable = false)
    var paidBy: PaidBy? = null,

    startDate: LocalDate,
    endDate: LocalDate? = null

) : ExpirableDateAssignmentEntity(startDate, endDate)
