package app.myliberty.easy_records.locations.business.retail.sale_payment.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleDataFetcher
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleUpdater
import app.myliberty.easy_records.locations.business.retail.sale_payment.SalePaymentEntity
import app.myliberty.easy_records.locations.business.retail.sale_payment.SalePaymentMapper
import app.myliberty.easy_records.locations.business.retail.sale_payment.SalePaymentRepository
import app.myliberty.easy_records.locations.business.retail.sale_payment.SalePaymentVoidEntity
import app.myliberty.easy_records.locations.business.retail.sale_payment.SalePaymentVoidHandlerForKafka
import app.myliberty.easy_records.locations.business.retail.sale_payment.SalePaymentVoidRepository
import app.myliberty.easy_records.locations.business.retail.sale_payment.SalePaymentWriter
import app.myliberty.easy_records.locations.business.retail.sale_payment.VoidedSalePayment
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFiscalPeriodGuard
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.PaymentStatusResolver
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SucceededSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.util.business.DisplayFormatters
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.UUID

@Service
@TransactionalOnLocationSchema
class SalePaymentService(
    private val salePaymentRepository: SalePaymentRepository,
    private val salePaymentVoidRepository: SalePaymentVoidRepository,
    private val saleDataFetcher: SaleDataFetcher,
    private val saleUpdater: SaleUpdater,
    private val salePaymentFetcher: SalePaymentFetcher,
    private val salePaymentWriter: SalePaymentWriter,
    private val salePaymentVoidHandlerForKafka: SalePaymentVoidHandlerForKafka,
    private val paymentMethodDataFetcher: PaymentMethodDataFetcher,
    private val saleFiscalPeriodGuard: SaleFiscalPeriodGuard,
    private val saleActivityRecorder: SaleActivityRecorder,
) {

    fun recordPayment(salePaymentCreateDto: SalePaymentCreateDto): SalePaymentResponseDto {
        val saleId = salePaymentCreateDto.saleId ?: throw SaleFailure(
            SaleFailureCode.Payment.SALE_ID_REQUIRED,
            "saleId is required"
        )
        val effectivePaymentDate = salePaymentCreateDto.paymentDate ?: DateTimes.Offset.Now.organization()
        saleFiscalPeriodGuard.requireOpenForDate(DateTimes.Local.atOrganizationZone(effectivePaymentDate))
        val (contactId, receivableTotal, saleStatus) = saleDataFetcher.lockAndGetSaleContext(saleId)
        SalePaymentValidator.guardOpenForPayment(saleStatus)
        val alreadyPaid = salePaymentFetcher.calculatePaidAmount(saleId)
        SalePaymentValidator.guardNotExceedingBalance(salePaymentCreateDto.amount.toBigDecimal(), receivableTotal.subtract(alreadyPaid))
        val writeResult = salePaymentWriter.write(
            saleId = saleId,
            contactId = contactId,
            receivableTotal = receivableTotal,
            newSalePayments = listOf(
                SalePaymentWriter.NewSalePayment(
                    paymentMethodId = salePaymentCreateDto.paymentMethodId,
                    amount = salePaymentCreateDto.amount.toBigDecimal(),
                    reference = salePaymentCreateDto.reference,
                    paymentDate = effectivePaymentDate,
                )
            ),
        )
        val savedSalePayment = writeResult.savedSalePayments.single()
        val updatedSaleVersion = saleUpdater.updatePaymentStatus(saleId, writeResult.newPaymentStatus)
        return SalePaymentMapper.toResponseDto(
            savedSalePayment,
            null,
            paymentMethodDataFetcher.getNamesById(),
            writeResult.newPaymentStatus,
            updatedSaleVersion,
        )
    }

    fun voidPayment(
        salePaymentVoidCreateDto: SalePaymentVoidCreateDto,
        saleActivityContext: SaleActivityContext? = null,
    ): SalePaymentResponseDto = voidPayments(listOf(salePaymentVoidCreateDto), saleActivityContext).single()

    fun voidPayments(
        salePaymentVoidCreateDtos: List<SalePaymentVoidCreateDto>,
        saleActivityContext: SaleActivityContext? = null,
    ): List<SalePaymentResponseDto> {
        saleFiscalPeriodGuard.requireOpenForDate(DateTimes.Local.Now.organization())
        val reasonBySalePaymentId = salePaymentVoidCreateDtos.associate { it.salePaymentId to it.reason }
        if (reasonBySalePaymentId.size != salePaymentVoidCreateDtos.size) {
            throw SaleFailure(
                SaleFailureCode.Payment.DUPLICATE_VOID_SELECTION,
                "The same payment was selected to void more than once"
            )
        }
        val payments = salePaymentRepository.findAllById(reasonBySalePaymentId.keys)
        if (payments.size != reasonBySalePaymentId.size) {
            throw SaleFailure(SaleFailureCode.Payment.VOID_PAYMENT_MISSING, "Some payments to void no longer exist")
        }
        val paymentsBySaleId = payments.groupBy { it.saleId }
        val saleContextBySaleId = saleDataFetcher.lockAndGetSaleContexts(paymentsBySaleId.keys.toList())
        val alreadyVoidedPaymentIds = salePaymentVoidRepository
            .findBySalePaymentIdIn(payments.map { it.requiredId() })
            .map { it.salePaymentId }
            .toSet()
        payments.forEach {
            SalePaymentValidator.guardNotAlreadyVoided(
                it.requiredId() in alreadyVoidedPaymentIds, it.requiredReference()
            )
        }
        saleContextBySaleId.values.forEach { SalePaymentValidator.guardSaleNotVoided(it.status) }

        val paidBySaleId = salePaymentFetcher.calculatePaidAmounts(saleContextBySaleId.keys.toList())
        val voidEntityByPaymentId = salePaymentVoidRepository
            .saveAll(
                payments.map { SalePaymentVoidEntity(it.requiredId(), reasonBySalePaymentId.getValue(it.requiredId())) }
            )
            .associateBy { it.salePaymentId }
        val paymentMethodNamesById = paymentMethodDataFetcher.getNamesById()
        val paymentStatusBySaleId = saleContextBySaleId.mapValues { (saleId, saleContext) ->
            val totalPaidAfterVoid = PaymentStatusResolver.paidTotalAfterVoid(
                paidBySaleId[saleId] ?: BigDecimal.ZERO, paymentsBySaleId.getValue(saleId).sumOf { it.amount }
            )
            PaymentStatusResolver.resolve(totalPaidAfterVoid, saleContext.receivableTotal)
        }
        val updatedSaleVersionBySaleId = saleUpdater.updatePaymentStatuses(paymentStatusBySaleId)
        saleActivityContext?.let { recordPaymentsVoided(it, payments, paymentMethodNamesById) }
        return saleContextBySaleId.flatMap { (saleId, saleContext) ->
            val salePayments = paymentsBySaleId.getValue(saleId)
            salePaymentVoidHandlerForKafka.publish(
                saleContext.contactId,
                salePayments.map { VoidedSalePayment(it, voidEntityByPaymentId.getValue(it.requiredId())) },
            )
            salePayments.map {
                SalePaymentMapper.toResponseDto(
                    it,
                    reasonBySalePaymentId.getValue(it.requiredId()),
                    paymentMethodNamesById,
                    paymentStatusBySaleId.getValue(saleId),
                    updatedSaleVersionBySaleId.getValue(saleId),
                )
            }
        }
    }

    private fun recordPaymentsVoided(
        saleActivityContext: SaleActivityContext,
        salePaymentEntities: List<SalePaymentEntity>,
        paymentMethodNamesById: Map<UUID, String>,
    ) {
        saleActivityRecorder.recordSucceededAll(
            salePaymentEntities.map { salePaymentEntity ->
                SucceededSaleActivity(
                    saleActivityContext,
                    SaleActivityAction.PAYMENT_VOIDED,
                    mapOf(
                        SaleActivityDetail.PAYMENT_METHOD to paymentMethodNamesById[salePaymentEntity.paymentMethodId],
                        SaleActivityDetail.AMOUNT to DisplayFormatters.formatCurrency(salePaymentEntity.amount),
                    ),
                )
            }
        )
    }
}
