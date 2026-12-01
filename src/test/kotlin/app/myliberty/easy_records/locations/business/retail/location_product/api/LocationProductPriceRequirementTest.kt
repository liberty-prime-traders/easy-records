package app.myliberty.easy_records.locations.business.retail.location_product.api

import app.myliberty.easy_records.cross_tier.retail.product.search.common.ProductSearchParameters
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductDto
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductEnricher
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductPagedSearch
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductRepository
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductWithAvailabilityAssembler
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.UnitConversionGraphFacade
import app.myliberty.easy_records.util.paging.PageRequest
import app.myliberty.easy_records.util.paging.PageResponse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class LocationProductPriceRequirementTest {

    private val locationProductPagedSearch = mock(LocationProductPagedSearch::class.java)
    private val locationProductDataFetcher = LocationProductDataFetcher(
        mock(LocationProductRepository::class.java),
        mock(UnitConversionGraphFacade::class.java),
        locationProductPagedSearch,
        mock(LocationProductEnricher::class.java),
        mock(LocationProductWithAvailabilityAssembler::class.java),
    )
    private val issuedSearches = mutableListOf<PageRequest<ProductSearchParameters, String>>()
    private val locationProductPageRequest =
        PageRequest(previousCursor = "", requestedSize = 10, parameters = LocationProductSearchParameters())

    @BeforeEach
    fun recordIssuedSearches() {
        `when`(locationProductPagedSearch.searchWithParameters(any())).thenAnswer { invocation ->
            issuedSearches.add(invocation.getArgument(0))
            PageResponse<LocationProductDto, String>(currentCursor = "", hasMore = false, contents = emptyList())
        }
    }

    // A sale lookup that listed an unpriced product would let the cashier pick a line the session then refuses.
    @Test
    fun `the sale lookup only finds products with a default sale price`() {
        locationProductDataFetcher.searchForSale(locationProductPageRequest)

        assertEquals(true, issuedSearches.single().parameters.requireDefaultSalePrice)
    }

    // Stock moves whether or not it is priced, so transfers and reports must still find an unpriced product.
    @Test
    fun `the availability lookup finds products without a default sale price`() {
        locationProductDataFetcher.searchAvailable(locationProductPageRequest)

        assertEquals(false, issuedSearches.single().parameters.requireDefaultSalePrice)
    }
}
