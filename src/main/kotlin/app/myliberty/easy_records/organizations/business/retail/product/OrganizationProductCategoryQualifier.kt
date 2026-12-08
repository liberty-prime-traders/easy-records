package app.myliberty.easy_records.organizations.business.retail.product

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.retail.product_category.api.ProductCategoryDataFetcher
import app.myliberty.easy_records.organizations.business.retail.product_group.api.ProductGroupDataFetcher
import org.mapstruct.Qualifier
import org.springframework.stereotype.Component
import java.util.UUID

@Qualifier
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class ProductCategoryName

@Qualifier
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class ProductCategoryId

@Component
@TransactionalOnOrganizationSchema
class OrganizationProductCategoryQualifier(
  private val productGroupDataFetcher: ProductGroupDataFetcher,
  private val productCategoryDataFetcher: ProductCategoryDataFetcher
) {

  @ProductCategoryName
  fun resolveCategoryName(productGroupId: UUID?): String? {
    val productGroup = productGroupId?.let { requestedGroupId ->
      productGroupDataFetcher.getAllGroupDtos().find { groupDto -> groupDto.id == requestedGroupId }
    }
    val categoryId = productGroup?.categoryId ?: return null
    return productCategoryDataFetcher.getCategoryNamesById()[categoryId]
  }

  @ProductCategoryId
  fun resolveCategoryId(productGroupId: UUID?): UUID? {
    val productGroup = productGroupId?.let { requestedGroupId ->
      productGroupDataFetcher.getAllGroupDtos().find { groupDto -> groupDto.id == requestedGroupId }
    }
    return productGroup?.categoryId
  }
}
