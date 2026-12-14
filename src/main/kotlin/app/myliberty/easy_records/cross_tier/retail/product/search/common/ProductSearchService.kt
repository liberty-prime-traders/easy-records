package app.myliberty.easy_records.cross_tier.retail.product.search.common

import app.myliberty.easy_records.util.paging.PageRequest
import app.myliberty.easy_records.util.paging.PageResponse
import app.myliberty.easy_records.util.queries.FetchesUsingSmartTextStrategy
import app.myliberty.easy_records.util.queries.QueryFormatter
import app.myliberty.easy_records.util.queries.QueryParameterNames
import app.myliberty.easy_records.util.queries.SearchStrategyExecutor
import app.myliberty.easy_records.util.queries.SqlQuery

abstract class ProductSearchService<DTO>(
  private val fetcher: FetchesUsingSmartTextStrategy<ProductSearchParameters, DTO>,
  private val queryBuilder: (ProductSearchParameters, String) -> SqlQuery,
  private val clientSideFilterThreshold: Int
) {

  protected abstract fun countAllProducts(): Long
  protected abstract fun findAllProducts(parameters: ProductSearchParameters): List<DTO>

  open fun searchWithParameters(
    requestedPage: PageRequest<ProductSearchParameters, String>
  ): PageResponse<DTO, String> {
    val sanitizedParameters = requestedPage.parameters.withSanitizedBarcodeValues()

    if (shouldUseClientSideFiltering()) {
      return loadAllProductsForClientFiltering(sanitizedParameters)
    }

    validateArraySizes(sanitizedParameters)
    val pageRequest = requestedPage.copy(parameters = sanitizedParameters)
    val searchText = pageRequest.parameters.searchText

    if (searchText.isNullOrBlank()) {
      return fetcher.fetch(pageRequest, false)
    }

    return SearchStrategyExecutor.executeWithRetry(
      searchText = searchText,
      pageRequest = pageRequest,
      fetcher = fetcher
    )
  }

  private fun validateArraySizes(productSearchParameters: ProductSearchParameters) {
    ProductSearchValidator.validateArraySizes(
      productSearchParameters.categoryIds,
      productSearchParameters.statusList,
      productSearchParameters.tagIds,
      productSearchParameters.barcodeValues
    )
  }

  private fun shouldUseClientSideFiltering(): Boolean {
    return clientSideFilterThreshold > 0 && countAllProducts() <= clientSideFilterThreshold
  }

  private fun loadAllProductsForClientFiltering(parameters: ProductSearchParameters): PageResponse<DTO, String> {
    return PageResponse(
      currentCursor = "",
      hasMore = false,
      contents = findAllProducts(parameters),
      requireClientSideFilter = true
    )
  }

  open fun generateFormattedQuery(pageRequest: PageRequest<ProductSearchParameters, String>): String {
    val sanitizedParameters = pageRequest.parameters.withSanitizedBarcodeValues()
    validateArraySizes(sanitizedParameters)
    val sqlQuery = queryBuilder(sanitizedParameters, pageRequest.previousCursor)
    return QueryFormatter.formatQueryWithParameters(sqlQuery, pageRequest.requestedSize, QueryParameterNames.PAGE_SIZE)
  }
}
