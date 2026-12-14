package app.myliberty.easy_records.organizations.business.retail.product_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.retail.product_category.ProductCategoryCache
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ProductCategoryDataFetcher(private val productCategoryCache: ProductCategoryCache) {

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun getCategoryNamesById(): Map<UUID, String> = productCategoryCache.getCategoryNamesById()
}
