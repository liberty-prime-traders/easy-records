package app.myliberty.easy_records.util.annotations

import app.myliberty.easy_records.organizations.business.core.location.api.LocationCapability

@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequiresLocationCapability(val value: LocationCapability)
