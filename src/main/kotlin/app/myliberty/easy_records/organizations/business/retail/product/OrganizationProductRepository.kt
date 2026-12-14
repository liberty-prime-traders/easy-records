package app.myliberty.easy_records.organizations.business.retail.product

import app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductReference
import app.myliberty.easy_records.organizations.business.retail.product.api.ProductStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface OrganizationProductRepository: JpaRepository<OrganizationProductEntity, UUID> {
    @Query("SELECT p FROM OrganizationProductEntity p ORDER BY lower(p.productName) ASC")
    fun findAllProducts(): List<OrganizationProductEntity>

    fun findFirstByNameKey(nameKey: String): OrganizationProductEntity?

    fun existsByProductGroupId(productGroupId: UUID): Boolean

    @Query("SELECT p.productGroupName FROM OrganizationProductEntity p WHERE p.id = :productId")
    fun findProductGroupNameById(productId: UUID): String

    @Query("" +
            "SELECT new app.myliberty.easy_records.organizations.business.retail.product.ProductGroupNameProjection(p.id, p.productGroupName)" +
            " FROM OrganizationProductEntity p WHERE p.id IN :productIds"
    )
    fun findProductGroupNamesByIdIn(productIds: Collection<UUID>): List<ProductGroupNameProjection>

    @Query("" +
            "SELECT new app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductReference(" +
            "p.id, p.productName, p.referenceNumber)" +
            " FROM OrganizationProductEntity p WHERE p.id IN :productIds"
    )
    fun findReferencesByIdIn(productIds: Collection<UUID>): List<OrganizationProductReference>

    fun existsByIdAndStatus(id: UUID, status: ProductStatus): Boolean

}

data class ProductGroupNameProjection(val id: UUID, val productGroupName: String)
