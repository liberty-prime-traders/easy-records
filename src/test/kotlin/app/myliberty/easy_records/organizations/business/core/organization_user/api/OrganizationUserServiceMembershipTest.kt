package app.myliberty.easy_records.organizations.business.core.organization_user.api

import app.myliberty.easy_records.organizations.business.core.organization_admin.api.OrganizationAdminService
import app.myliberty.easy_records.organizations.business.core.organization_user.OrganizationUserCache
import app.myliberty.easy_records.organizations.business.core.organization_user.OrganizationUserDto
import app.myliberty.easy_records.organizations.business.core.organization_user.OrganizationUserMapper
import app.myliberty.easy_records.organizations.business.core.permission_assignment.api.OrgPermissionAssignmentService
import app.myliberty.easy_records.organizations.business.core.role_assignment.api.OrgRoleAssignmentService
import app.myliberty.easy_records.platform.business.sysuser.api.SysUserService
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

class OrganizationUserServiceMembershipTest {

    @Test
    fun `terminated membership is not treated as active membership`() {
        val userId = UUID.randomUUID()
        val organizationUserCache = mock(OrganizationUserCache::class.java)
        val organizationAdminService = mock(OrganizationAdminService::class.java)
        `when`(organizationAdminService.isOrganizationAdmin()).thenReturn(false)
        `when`(organizationUserCache.getOrganizationUsers()).thenReturn(
            listOf(
                OrganizationUserDto(
                    id = UUID.randomUUID(),
                    createdById = UUID.randomUUID(),
                    createdOn = OffsetDateTime.now().minusDays(2),
                    referenceNumber = "OU0001",
                    userId = userId,
                    endOn = OffsetDateTime.now().minusDays(1)
                )
            )
        )
        val service = OrganizationUserService(
            organizationUserCache,
            organizationAdminService,
            mock(OrganizationUserMapper::class.java),
            mock(OrgRoleAssignmentService::class.java),
            mock(OrgPermissionAssignmentService::class.java),
            mock(SysUserService::class.java)
        )

        assertFalse(service.isOrganizationMember(userId))
    }
}
