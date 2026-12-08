package app.myliberty.easy_records.organizations.business.retail.product_group.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.retail.product_group.ProductGroupCache
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ProductGroupDataFetcher(private val productGroupCache: ProductGroupCache) {

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun getAllGroupDtos(): Collection<ProductGroupDto> = productGroupCache.findAllProductGroups()

    fun isCategoryInUse(categoryId: UUID): Boolean =
        productGroupCache.findAllProductGroups().any { productGroupDto -> productGroupDto.categoryId == categoryId }
}
