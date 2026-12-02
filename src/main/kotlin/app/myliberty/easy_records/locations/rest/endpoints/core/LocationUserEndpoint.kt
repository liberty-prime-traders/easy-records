package app.myliberty.easy_records.locations.rest.endpoints.core

import app.myliberty.easy_records.cross_tier.core.authority.MembershipUserSummary
import app.myliberty.easy_records.cross_tier.core.authority.UserAccessDetail
import app.myliberty.easy_records.locations.business.core.location_user.api.LocationUserResponseDto
import app.myliberty.easy_records.locations.business.core.location_user.api.LocationUserService
import app.myliberty.easy_records.util.enums.EsrPermissionNames
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import app.myliberty.easy_records.util.annotations.CoreEndpoint

@CoreEndpoint
@RestController
@RequestMapping("secured/location-users")
class LocationUserEndpoint(private val locationUserService: LocationUserService) {

    @GetMapping
    @PreAuthorize("hasAuthority('${EsrPermissionNames.VIEW_USERS_OF_LOCATION}')")
    fun getLocationUsers(): Collection<MembershipUserSummary> {
        return locationUserService.getLocationUserSummaries()
    }

    @GetMapping("access")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.VIEW_USERS_OF_LOCATION}')")
    fun getUserAccess(@RequestParam userId: UUID): UserAccessDetail {
        return locationUserService.getUserAccessDetail(userId)
    }

    @PostMapping
    @PreAuthorize("hasAuthority('${EsrPermissionNames.ADD_USER_TO_LOCATION}')")
    fun createLocationUsers(@RequestBody userIds: List<UUID>): Collection<MembershipUserSummary> {
        return locationUserService.createLocationUsers(userIds)
    }

    @PostMapping("terminate")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.REMOVE_USER_FROM_LOCATION}')")
    fun terminateUsers(@RequestBody locationUserIds: List<UUID>): Collection<LocationUserResponseDto> {
        return locationUserService.terminateLocationUsers(locationUserIds)
    }
}
