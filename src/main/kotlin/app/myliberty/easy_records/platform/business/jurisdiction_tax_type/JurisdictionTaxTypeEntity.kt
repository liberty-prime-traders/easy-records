package app.myliberty.easy_records.platform.business.jurisdiction_tax_type

import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxCode
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxCodeConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Table
import app.myliberty.easy_records.util.model.HasCreatorEntity
import app.myliberty.easy_records.util.model.TableNames
import org.hibernate.envers.Audited
import java.util.UUID

@Audited
@Entity
@Table(name = TableNames.JURISDICTION_TAX_TYPE)
class JurisdictionTaxTypeEntity(

    @Column(name = "tax_type_id", nullable = false, updatable = false)
    var taxTypeId: UUID,

    @Column(name = "jurisdiction_id", nullable = false, updatable = false)
    var jurisdictionId: UUID,

    @Convert(converter = JurisdictionTaxCodeConverter::class)
    @Column(name = "code", length = 20, nullable = false, updatable = false)
    var code: JurisdictionTaxCode,

    @Column(name = "active", nullable = false)
    var active: Boolean = true

) : HasCreatorEntity()
