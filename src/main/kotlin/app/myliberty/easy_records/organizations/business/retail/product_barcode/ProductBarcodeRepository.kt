package app.myliberty.easy_records.organizations.business.retail.product_barcode

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface ProductBarcodeRepository : JpaRepository<ProductBarcodeEntity, UUID> {

    @Query("""
        SELECT pb FROM ProductBarcodeEntity pb
        WHERE pb.barcodeValue = :barcodeValue
        AND pb.endOn IS NULL
    """)
    fun findActiveByBarcodeValue(@Param("barcodeValue") barcodeValue: String): ProductBarcodeEntity?

    @Query("""
        SELECT pb FROM ProductBarcodeEntity pb
        WHERE pb.barcodeValue IN :barcodeValues
        AND pb.endOn IS NULL
    """)
    fun findActiveByBarcodeValueIn(
        @Param("barcodeValues") barcodeValues: Collection<String>
    ): List<ProductBarcodeEntity>

    fun findAllByOrgProductId(orgProductId: UUID): List<ProductBarcodeEntity>
}
