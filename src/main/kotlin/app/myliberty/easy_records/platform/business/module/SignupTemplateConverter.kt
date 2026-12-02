package app.myliberty.easy_records.platform.business.module

import app.myliberty.easy_records.cross_tier.core.module.SignupTemplate
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter(autoApply = true)
class SignupTemplateConverter : EnumConverter<SignupTemplate>(SignupTemplate::class.java)
