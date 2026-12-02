package app.myliberty.easy_records.platform.business.organization.api

import app.myliberty.easy_records.cross_tier.core.module.SignupTemplate
import java.io.Serializable
import java.util.UUID

data class OrganizationInsertDto(
    val name: String,
    val subdomain: String,
    val passCode: UUID,
    val description: String? = null,
    val hidden: Boolean = false,
    val timezone: String = "Africa/Addis_Ababa",
    val signupTemplate: SignupTemplate? = null,
) : Serializable
