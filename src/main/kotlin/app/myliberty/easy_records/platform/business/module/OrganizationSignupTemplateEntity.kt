package app.myliberty.easy_records.platform.business.module

import app.myliberty.easy_records.cross_tier.core.module.SignupTemplate
import app.myliberty.easy_records.util.model.HasCreatorEntity
import app.myliberty.easy_records.util.model.TableNames
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = TableNames.ORGANIZATION_SIGNUP_TEMPLATE)
class OrganizationSignupTemplateEntity(

    @Column(name = "organization_id", nullable = false, updatable = false)
    var organizationId: UUID,

    @Column(name = "template", length = 5, nullable = false, updatable = false)
    var template: SignupTemplate,
) : HasCreatorEntity()
