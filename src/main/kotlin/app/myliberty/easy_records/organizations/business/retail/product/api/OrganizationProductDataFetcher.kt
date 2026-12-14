package app.myliberty.easy_records.organizations.business.retail.product.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.retail.product.OrganizationProductDto
import app.myliberty.easy_records.organizations.business.retail.product.OrganizationProductMapper
import app.myliberty.easy_records.organizations.business.retail.product.OrganizationProductRepository
import app.myliberty.easy_records.util.business.StringUtils
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class OrganizationProductDataFetcher(
    private val organizationProductRepository: OrganizationProductRepository,
    private val organizationProductMapper: OrganizationProductMapper
) {

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun isProductGroupInUse(productGroupId: UUID): Boolean = organizationProductRepository.existsByProductGroupId(productGroupId)

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun isDuplicateProductName(productName: String): Boolean =
        organizationProductRepository.findFirstByNameKey(StringUtils.alphanumericKey(productName)) != null

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findProductDtoById(orgProductId: UUID): OrganizationProductDto? =
        organizationProductRepository.findById(orgProductId)
            .map { organizationProductEntity -> organizationProductMapper.toDomainDto(organizationProductEntity) }
            .orElse(null)

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun isExistingProduct(orgProductId: UUID): Boolean = organizationProductRepository.existsById(orgProductId)

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findProductReferencesById(orgProductIds: Collection<UUID>): Map<UUID, OrganizationProductReference> =
        organizationProductRepository.findReferencesByIdIn(orgProductIds).associateBy { it.id }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun isActiveProduct(orgProductId: UUID): Boolean =
        organizationProductRepository.existsByIdAndStatus(orgProductId, ProductStatus.ACTIVE)
}
