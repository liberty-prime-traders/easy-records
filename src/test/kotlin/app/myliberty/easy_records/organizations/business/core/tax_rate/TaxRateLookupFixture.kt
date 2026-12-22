package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.mappers.MoneyQualifier
import app.myliberty.easy_records.util.business.mappers.StringQualifier
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.UUID

class TaxRateLookupFixture {

    val taxRateRepository: TaxRateRepository = mock(TaxRateRepository::class.java)
    val taxRateMapper = TaxRateMapperImpl(StringQualifier, MoneyQualifier)
    val taxRateLookup = TaxRateLookup(taxRateRepository, taxRateMapper)

    fun holding(vararg taxRateDtos: TaxRateDto) = holding(taxRateDtos.toList())

    fun holding(taxRateDtos: List<TaxRateDto>) {
        val taxRateEntities = taxRateDtos.map { taxRateMapper.toEntity(it) }
        `when`(taxRateRepository.findAllByOrgJurisdictionTaxTypeId(anyNonNull<UUID>())).thenAnswer { invocation ->
            val orgJurisdictionTaxTypeId = invocation.getArgument<UUID>(0)
            taxRateEntities.filter { it.orgJurisdictionTaxTypeId == orgJurisdictionTaxTypeId }
        }
        val anyCategoryIds = anyNonNull<Collection<UUID>>()
        `when`(taxRateRepository.findAllByOrgTaxTypeCategoryIdIn(anyCategoryIds)).thenAnswer { invocation ->
            val orgTaxTypeCategoryIds = invocation.getArgument<Collection<UUID>>(0)
            taxRateEntities.filter { it.orgTaxTypeCategoryId in orgTaxTypeCategoryIds }
        }
    }
}
