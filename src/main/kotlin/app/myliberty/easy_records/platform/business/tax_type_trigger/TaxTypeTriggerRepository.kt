package app.myliberty.easy_records.platform.business.tax_type_trigger

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface TaxTypeTriggerRepository : JpaRepository<TaxTypeTriggerEntity, UUID> {

    fun findAllByTaxTypeId(taxTypeId: UUID): List<TaxTypeTriggerEntity>

    fun findAllByTaxTypeIdIn(taxTypeIds: Collection<UUID>): List<TaxTypeTriggerEntity>
}
