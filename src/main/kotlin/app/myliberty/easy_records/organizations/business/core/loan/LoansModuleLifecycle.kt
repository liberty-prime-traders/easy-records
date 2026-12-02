package app.myliberty.easy_records.organizations.business.core.loan

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.organizations.business.core.loan.api.LoanStatus
import app.myliberty.easy_records.platform.business.module.api.ModuleLifecycle
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service

@Service
@TransactionalOnOrganizationSchema(readOnly = true)
class LoansModuleLifecycle(
    private val loanStatusRepository: LoanStatusRepository,
) : ModuleLifecycle {

    override val module = Module.LOANS

    override fun checkRemovable() {
        if (loanStatusRepository.existsByStatus(LoanStatus.OPEN)) {
            throw LibertyGenericException("Loans cannot be deactivated while loans are outstanding")
        }
    }
}
