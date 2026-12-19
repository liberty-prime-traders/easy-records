package app.myliberty.easy_records.organizations.business.core.payment_method.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.organizations.business.core.account.api.AccountService
import app.myliberty.easy_records.organizations.business.core.payment_method.PaymentAccountValidator
import app.myliberty.easy_records.organizations.business.core.payment_method.PaymentMethodCache
import app.myliberty.easy_records.organizations.business.core.payment_method.PaymentMethodMapper
import app.myliberty.easy_records.platform.business.module.api.ModuleResolver
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.exceptions.DeletingNonExistingRecordException
import app.myliberty.easy_records.util.exceptions.QueriedByEmptyIdException
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.springframework.stereotype.Service
import java.util.Objects
import java.util.Optional
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema
class PaymentMethodService(
    private val paymentMethodMapper: PaymentMethodMapper,
    private val paymentMethodCache: PaymentMethodCache,
    private val paymentAccountValidator: PaymentAccountValidator,
    private val accountService: AccountService,
    private val moduleResolver: ModuleResolver
) {

    fun createPaymentMethod(paymentMethodInsertDto: PaymentMethodInsertDto): PaymentMethodResponseDto {
        val trimmedName = validateNameOnSave(Optional.ofNullable(paymentMethodInsertDto.name))
        paymentAccountValidator.validate(paymentMethodInsertDto.accountCode)
        val acceptedAtPointOfSale = resolveAcceptedAtPointOfSale(paymentMethodInsertDto.acceptedAtPointOfSale)
        val dto = paymentMethodCache.create(
            paymentMethodInsertDto.copy(name = trimmedName, acceptedAtPointOfSale = acceptedAtPointOfSale)
        )
        val accountNamesByCode = accountService.getAccountNamesByCode()
        return paymentMethodMapper.toResponseDto(dto, accountNamesByCode[dto.accountCode])
    }

    private fun validateNameOnSave(optionalName: Optional<String>?, id: UUID? = null): String {
        val name = StringUtils.getValueOrException(optionalName, "A Payment Method must have a name")
        paymentMethodCache.getAllPaymentMethods()
            .find { StringUtils.isEquivalent(it.name, name) && !Objects.equals(it.id, id) }
            ?.let { throw LibertyGenericException("A Payment Method using the name '$name' already exists") }
        return name
    }

    fun updatePaymentMethod(paymentMethodUpdateDto: PaymentMethodUpdateDto): PaymentMethodResponseDto {
        val id = paymentMethodUpdateDto.id ?: throw QueriedByEmptyIdException()
        val existing = paymentMethodCache.getAllPaymentMethods().find { it.id == id } ?: throw UpdatingNonExistingRecordException()
        paymentMethodUpdateDto.name?.let { validateNameOnSave(it, paymentMethodUpdateDto.id) }
        val updated = paymentMethodUpdateDto.applyTo(existing)
        paymentAccountValidator.validate(updated.accountCode)
        val turningOnForPointOfSale = updated.acceptedAtPointOfSale && !existing.acceptedAtPointOfSale
        if (turningOnForPointOfSale) requireSalesModuleHeld()
        val saved = paymentMethodCache.save(updated)
        val accountNamesByCode = accountService.getAccountNamesByCode()
        return paymentMethodMapper.toResponseDto(saved, accountNamesByCode[saved.accountCode])
    }

    fun deletePaymentMethod(id: UUID) {
        paymentMethodCache.getAllPaymentMethods().find { it.id == id } ?: throw DeletingNonExistingRecordException()
        paymentMethodCache.deletePaymentMethod(id)
    }

    private fun resolveAcceptedAtPointOfSale(requestedAcceptedAtPointOfSale: Boolean?): Boolean {
        if (requestedAcceptedAtPointOfSale == true) requireSalesModuleHeld()
        return requestedAcceptedAtPointOfSale ?: isSalesModuleHeld()
    }

    private fun requireSalesModuleHeld() {
        if (!isSalesModuleHeld()) {
            throw LibertyGenericException(
                "A Payment Method can only be accepted at Point of Sale when the Sales module is enabled"
            )
        }
    }

    private fun isSalesModuleHeld(): Boolean {
        val organizationId = SessionContextProvider.getOrganizationId()
        return Module.SALES in moduleResolver.heldAtAnyLocation(organizationId)
    }
}
