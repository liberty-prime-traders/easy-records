package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category

import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryService
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.DefaultCategoryStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryChangeDto
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.util.MessageBlock
import app.myliberty.easy_records.util.MessagePart
import app.myliberty.easy_records.util.MessageParts
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.util.UUID

@Component
class OrgTaxTypeDefaultCategoryValidator(
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val orgTaxTypeDefaultCategoryRepository: OrgTaxTypeDefaultCategoryRepository,
    private val orgTaxTypeCategoryService: OrgTaxTypeCategoryService
) {

    fun validateDeletableAfterLock(defaultCategory: OrgTaxTypeDefaultCategoryEntity) {
        val status = DefaultCategoryStatus.of(
            defaultCategory.startDate,
            defaultCategory.endDate,
            DateTimes.Local.Now.organization()
        )
        if (status != DefaultCategoryStatus.FUTURE)
            throw LibertyGenericException("A default that has started can't be deleted. Schedule a new one instead.")
    }

    fun validateChangeAfterLock(
        orgTaxTypeDefaultCategoryChangeDto: OrgTaxTypeDefaultCategoryChangeDto,
        jurisdictionTaxTypeId: UUID
    ) {
        val taxType = jurisdictionTaxTypeFetcher.getTaxType(jurisdictionTaxTypeId)
        if (taxType.taxApplicationLevel == TaxApplicationLevel.TRANSACTION)
            throw LibertyGenericException(
                "This tax type applies to the whole transaction, so it has no default tax category"
            )
        val requestedTaxCategory = orgTaxTypeDefaultCategoryChangeDto.taxCategory
        if (requestedTaxCategory !in taxType.supportedTaxCategories())
            throw LibertyGenericException(
                "${taxLabelOf(jurisdictionTaxTypeId)} doesn't support the ${requestedTaxCategory.label} " +
                    "tax category. Choose a tax category it supports."
            )
        val today = DateTimes.Local.Now.organization()
        if (!orgTaxTypeDefaultCategoryChangeDto.startDate.isAfter(today))
            throw startTooEarlyRefusal(
                MessagePart.plain("A new default must start after today, "),
                MessagePart.boldDate(today),
                MessagePart.plain(".")
            )

        val occupiedUntil = orgTaxTypeDefaultCategoryRepository
            .findAllByOrgJurisdictionTaxTypeId(orgTaxTypeDefaultCategoryChangeDto.orgJurisdictionTaxTypeId)
            .maxOfOrNull { it.endDate ?: it.startDate }
        if (occupiedUntil != null && !orgTaxTypeDefaultCategoryChangeDto.startDate.isAfter(occupiedUntil))
            throw startTooEarlyRefusal(
                MessagePart.plain("Default tax categories are already set up to "),
                MessagePart.boldDate(occupiedUntil),
                MessagePart.plain(".")
            )
        val firstDayWithoutRate = orgTaxTypeCategoryService.findFirstDayWithoutRate(
            orgTaxTypeDefaultCategoryChangeDto.orgJurisdictionTaxTypeId,
            requestedTaxCategory,
            orgTaxTypeDefaultCategoryChangeDto.startDate
        )
        if (firstDayWithoutRate != null)
            throw categoryHasNoRateRefusal(
                orgTaxTypeDefaultCategoryChangeDto,
                jurisdictionTaxTypeId,
                firstDayWithoutRate
            )
    }

    private fun startTooEarlyRefusal(vararg reasonParts: MessagePart) = LibertyGenericException(
        MessageParts.ofBlocks(
            MessageBlock.text("The new default must start later.", *reasonParts),
            MessageBlock.text(MessagePart.plain("Choose a later start date."))
        )
    )

    private fun categoryHasNoRateRefusal(
        orgTaxTypeDefaultCategoryChangeDto: OrgTaxTypeDefaultCategoryChangeDto,
        jurisdictionTaxTypeId: UUID,
        firstDayWithoutRate: LocalDate
    ): LibertyGenericException {
        val taxLabel = taxLabelOf(jurisdictionTaxTypeId)
        val categoryLabel = orgTaxTypeDefaultCategoryChangeDto.taxCategory.label
        val startDate = orgTaxTypeDefaultCategoryChangeDto.startDate
        val noRateOnStartDate = firstDayWithoutRate == startDate
        val whatIsMissing =
            if (noRateOnStartDate) noRateOnStartDateParts(taxLabel, categoryLabel, startDate)
            else rateRunsOutParts(taxLabel, categoryLabel, startDate, firstDayWithoutRate)
        val nextStep =
            if (noRateOnStartDate) addRateFromStartDateParts(categoryLabel)
            else extendRateParts(categoryLabel, firstDayWithoutRate)
        return LibertyGenericException(
            MessageParts.ofBlocks(
                MessageBlock.text("The default tax category can't be changed yet.", *whatIsMissing),
                MessageBlock.text(*nextStep)
            )
        )
    }

    private fun noRateOnStartDateParts(taxLabel: String, categoryLabel: String, startDate: LocalDate) = arrayOf(
        MessagePart.bold(taxLabel),
        MessagePart.plain(" has no "),
        MessagePart.bold(categoryLabel),
        MessagePart.plain(" rate on "),
        MessagePart.boldDate(startDate),
        MessagePart.plain(", so products can't start using it as their default then.")
    )

    private fun rateRunsOutParts(
        taxLabel: String,
        categoryLabel: String,
        startDate: LocalDate,
        firstDayWithoutRate: LocalDate
    ) = arrayOf(
        MessagePart.bold(taxLabel),
        MessagePart.plain(" has a "),
        MessagePart.bold(categoryLabel),
        MessagePart.plain(" rate on "),
        MessagePart.boldDate(startDate),
        MessagePart.plain(", but nothing covers "),
        MessagePart.boldDate(firstDayWithoutRate),
        MessagePart.plain(" onward. The default stays in place until you change it, "),
        MessagePart.plain("so products would be left without a rate.")
    )

    private fun addRateFromStartDateParts(categoryLabel: String) = arrayOf(
        MessagePart.plain("Add a "),
        MessagePart.bold(categoryLabel),
        MessagePart.plain(" rate under "),
        MessagePart.bold("Tax Rates"),
        MessagePart.plain(" that starts on or before that date, then schedule the change again.")
    )

    private fun extendRateParts(categoryLabel: String, firstDayWithoutRate: LocalDate) = arrayOf(
        MessagePart.plain("Under "),
        MessagePart.bold("Tax Rates"),
        MessagePart.plain(", extend the "),
        MessagePart.bold(categoryLabel),
        MessagePart.plain(" rate or add one that starts on "),
        MessagePart.boldDate(firstDayWithoutRate),
        MessagePart.plain(", and leave the last rate without an end date. Then schedule the change again.")
    )

    private fun taxLabelOf(jurisdictionTaxTypeId: UUID): String =
        jurisdictionTaxTypeFetcher.buildIndex().getValue(jurisdictionTaxTypeId).label
}
