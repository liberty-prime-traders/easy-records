package app.myliberty.easy_records.platform.business.organization.api

import app.myliberty.easy_records.cross_tier.core.module.Module

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID

class OrganizationResponseDtoTest {

    @Test
    fun `an organization has its business as its only module`() {
        assertEquals(setOf(Module.RETAIL), organizationOf(OrganizationBusinessType.RETAIL).modules)
        assertEquals(setOf(Module.RENTAL), organizationOf(OrganizationBusinessType.RENTAL).modules)
    }

    private fun organizationOf(businessType: OrganizationBusinessType) = OrganizationResponseDto(
        id = UUID.randomUUID(),
        createdBy = "Fake Platform Admin",
        createdOn = null,
        name = "Test Organization",
        description = null,
        hidden = false,
        currentDbVersion = null,
        creationPassReferenceNumber = null,
        subdomain = "test",
        referenceNumber = null,
        businessType = businessType
    )
}
