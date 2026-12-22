package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.util.MessageBlock
import app.myliberty.easy_records.util.MessageBlockType
import app.myliberty.easy_records.util.MessagePart
import app.myliberty.easy_records.util.MessageParts
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.util.UUID

@Component
class TaxRateOverlapValidator {

    fun validateForCreate(
        taxTypeRates: TaxTypeRates,
        orgTaxTypeCategoryId: UUID?,
        startDate: LocalDate,
        endDate: LocalDate?,
        openRateToClose: TaxRateDto?
    ) {
        taxTypeRates.findOverlappingRates(orgTaxTypeCategoryId, startDate, endDate, null)
            .firstOrNull { it.id != openRateToClose?.id }
            ?.let { throwOverlapError(it) }
        val today = DateTimes.Local.Now.organization()
        if (openRateToClose != null && !startDate.isAfter(today))
            throw startTooEarlyToCloseRefusal(openRateToClose, today)
    }

    fun validateEndDateChange(taxRateDto: TaxRateDto, updatedEndDate: LocalDate?, taxTypeRates: TaxTypeRates) {
        taxTypeRates.findOverlappingRates(
            taxRateDto.orgTaxTypeCategoryId,
            taxRateDto.startDate,
            updatedEndDate,
            taxRateDto.id
        ).firstOrNull()?.let { throwOverlapError(it) }
    }

    private fun throwOverlapError(conflict: TaxRateDto) {
        val conflictParts = listOf(
            MessagePart.bold(conflict.name),
            MessagePart.plain(" starts on "),
            MessagePart.boldDate(conflict.startDate)
        ) + expiryParts(conflict.endDate)
        throw LibertyGenericException(
            MessageParts.ofBlocks(
                MessageBlock(MessageBlockType.TEXT, conflictParts, "These dates overlap another rate."),
                MessageBlock.text(MessagePart.plain("Change the dates so the two rates don't overlap."))
            )
        )
    }

    private fun startTooEarlyToCloseRefusal(openRate: TaxRateDto, today: LocalDate) = LibertyGenericException(
        MessageParts.ofBlocks(
            MessageBlock.text(
                "The new rate must start later.",
                MessagePart.bold(openRate.name),
                MessagePart.plain(" has no end date, so the new rate replaces it. "),
                MessagePart.plain("It must start after today, "),
                MessagePart.boldDate(today),
                MessagePart.plain(".")
            ),
            MessageBlock.text(MessagePart.plain("Choose a later start date."))
        )
    )

    private fun expiryParts(endDate: LocalDate?): List<MessagePart> {
        if (endDate == null) return listOf(MessagePart.plain(" and never expires."))
        return listOf(MessagePart.plain(" and expires on "), MessagePart.boldDate(endDate), MessagePart.plain("."))
    }
}
