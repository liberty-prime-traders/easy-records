package app.myliberty.easy_records.organizations.business.core.payment_method.api

import app.myliberty.easy_records.organizations.business.core.payment_method.PaymentMethodDto
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import java.io.Serializable
import java.util.Optional
import java.util.UUID

data class PaymentMethodUpdateDto(
    val id: UUID? = null,
    val name: Optional<String>? = null,
    val description: Optional<String>? = null,
    val accountCode: Optional<String>? = null,
    val acceptedAtPointOfSale: Boolean? = null
): Serializable {

    fun applyTo(existingPaymentMethodDto: PaymentMethodDto): PaymentMethodDto = existingPaymentMethodDto.copy(
        name = StringUtils.useIfProvided(name, existingPaymentMethodDto.name) ?: existingPaymentMethodDto.name,
        description = StringUtils.useIfProvided(description, existingPaymentMethodDto.description),
        accountCode = StringUtils.useIfProvided(accountCode, existingPaymentMethodDto.accountCode)
            ?: throw LibertyGenericException("A Payment Method must have an account"),
        acceptedAtPointOfSale = acceptedAtPointOfSale ?: existingPaymentMethodDto.acceptedAtPointOfSale
    )
}
