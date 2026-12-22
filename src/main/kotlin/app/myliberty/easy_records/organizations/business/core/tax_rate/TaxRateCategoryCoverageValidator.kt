package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferenceKind
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferences
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.util.MessageBlock
import app.myliberty.easy_records.util.MessagePart
import app.myliberty.easy_records.util.MessageParts
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.time.LocalDate

@Component
class TaxRateCategoryCoverageValidator(
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val taxRateLookup: TaxRateLookup,
    private val orgTaxTypeCategoryFetcher: OrgTaxTypeCategoryFetcher,
    private val taxCategoryReferences: TaxCategoryReferences
) {

    fun validateEndDateKeepsCategoryCovered(taxRateDto: TaxRateDto, newEndDate: LocalDate) {
        val orgTaxTypeCategoryId = taxRateDto.orgTaxTypeCategoryId ?: return
        val dayAfterNewEndDate = newEndDate.plusDays(1)
        val anotherRateCoversTheDayAfter =
            taxRateLookup.hasRateInForceOn(orgTaxTypeCategoryId, dayAfterNewEndDate, taxRateDto.id)
        if (anotherRateCoversTheDayAfter) return
        val summaries = taxCategoryReferences.summarize(
            listOf(orgTaxTypeCategoryId),
            dayAfterNewEndDate,
            setOf(TaxCategoryReferenceKind.DEFAULT, TaxCategoryReferenceKind.OVERRIDE)
        )
        val blockingReferences = summaries[orgTaxTypeCategoryId].orEmpty()
        if (blockingReferences.isEmpty()) return
        val taxCategory = orgTaxTypeCategoryFetcher
            .getTaxCategoryByIds(listOf(orgTaxTypeCategoryId))
            .getValue(orgTaxTypeCategoryId)
        val jurisdictionTaxTypeId = orgJurisdictionTaxTypeFetcher
            .getDto(taxRateDto.orgJurisdictionTaxTypeId)
            .jurisdictionTaxTypeId
        val taxTypeLabel = jurisdictionTaxTypeFetcher.buildIndex().getValue(jurisdictionTaxTypeId).label
        val usedBy = blockingReferences.map { it.description() }
        throw categoryStillInUseRefusal(newEndDate, taxCategory.label, taxTypeLabel, usedBy)
    }

    private fun categoryStillInUseRefusal(
        newEndDate: LocalDate,
        categoryLabel: String,
        taxTypeLabel: String,
        usedBy: List<String>
    ) = LibertyGenericException(
        MessageParts.ofBlocks(
            MessageBlock.text(
                "This rate can't be ended on that date.",
                MessagePart.plain("You can't end this rate on "),
                MessagePart.boldDate(newEndDate),
                MessagePart.plain(".")
            ),
            MessageBlock.text(
                MessagePart.plain("It is the only "),
                MessagePart.bold(categoryLabel),
                MessagePart.plain(" rate for "),
                MessagePart.bold(taxTypeLabel),
                MessagePart.plain(", and "),
                MessagePart.bold(categoryLabel),
                MessagePart.plain(" is still used by:")
            ),
            MessageBlock.list(*usedBy.map { MessagePart.plain(it) }.toTypedArray()),
            MessageBlock.text(MessagePart.plain("Move those to another tax category first, then end this rate."))
        )
    )
}
