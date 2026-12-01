package app.myliberty.easy_records.platform.business.organization

import app.myliberty.easy_records.platform.business.organization.api.OrganizationBusinessType
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter
class OrganizationBusinessTypeConverter : EnumConverter<OrganizationBusinessType>(OrganizationBusinessType::class.java)
