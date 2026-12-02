package app.myliberty.easy_records.organizations.business.core.loan

import app.myliberty.easy_records.organizations.business.core.loan.api.LoanStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface LoanStatusRepository : JpaRepository<LoanStatusEntity, UUID> {

    fun existsByStatus(status: LoanStatus): Boolean
}
