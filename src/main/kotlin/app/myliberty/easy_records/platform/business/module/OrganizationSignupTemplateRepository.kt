package app.myliberty.easy_records.platform.business.module

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface OrganizationSignupTemplateRepository : JpaRepository<OrganizationSignupTemplateEntity, UUID>
