package app.myliberty.easy_records.organizations.business.retail.product_barcode.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeEntity
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeInsertDto
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeMapper
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeRepository
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeValidator
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema
class ProductBarcodeService(
    private val productBarcodeRepository: ProductBarcodeRepository,
    private val productBarcodeMapper: ProductBarcodeMapper,
    private val productBarcodeValidator: ProductBarcodeValidator
) {

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findBarcodesByOrgProductId(orgProductId: UUID): List<ProductBarcodeResponseDto> =
        productBarcodeRepository.findAllByOrgProductId(orgProductId)
            .sortedWith(ACTIVE_BEFORE_EXPIRED_THEN_OLDEST_FIRST)
            .map { productBarcodeEntity -> productBarcodeMapper.toResponseDto(productBarcodeEntity) }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun lookup(rawBarcodeValue: String): BarcodeLookupResponseDto {
        val barcodeValue = StringUtils.normalize(rawBarcodeValue)
        productBarcodeValidator.validateFormat(barcodeValue)
        val owningProductBarcodeEntity = productBarcodeRepository.findActiveByBarcodeValue(barcodeValue)
        return BarcodeLookupResponseDto(
            barcodeValue = barcodeValue,
            barcodeType = BarcodeType.requiredForBarcodeValue(barcodeValue),
            owningBarcode = owningProductBarcodeEntity?.let { productBarcodeMapper.toResponseDto(it) },
            owningProductId = owningProductBarcodeEntity?.orgProductId,
            canRegister = owningProductBarcodeEntity == null
        )
    }

    fun attachBarcode(orgProductId: UUID, productBarcodeAttachDto: ProductBarcodeAttachDto): ProductBarcodeResponseDto {
        val barcodeValue = StringUtils.normalize(productBarcodeAttachDto.barcodeValue)
        val activeProductBarcodeEntity = productBarcodeRepository.findActiveByBarcodeValue(barcodeValue)
        if (activeProductBarcodeEntity?.orgProductId == orgProductId) {
            return productBarcodeMapper.toResponseDto(activeProductBarcodeEntity)
        }
        productBarcodeValidator.validateAttach(orgProductId, barcodeValue)
        return saveNew(orgProductId, listOf(barcodeValue)).single()
    }

    fun registerBarcodesOfNewProduct(
        orgProductId: UUID,
        rawBarcodeValues: List<String>
    ): List<ProductBarcodeResponseDto> {
        if (rawBarcodeValues.isEmpty()) return emptyList()
        // distinct, not a Set: conflicts are reported in the order the values were entered
        val barcodeValues = rawBarcodeValues.distinct()
            .map { rawBarcodeValue -> StringUtils.normalize(rawBarcodeValue) }
        productBarcodeValidator.validateNewProductBarcodes(barcodeValues)
        return saveNew(orgProductId, barcodeValues)
    }

    fun expireBarcode(productBarcodeId: UUID): ProductBarcodeResponseDto {
        val productBarcodeEntity = productBarcodeRepository.findById(productBarcodeId)
            .orElseThrow { UpdatingNonExistingRecordException() }
        if (productBarcodeEntity.endOn != null) {
            return productBarcodeMapper.toResponseDto(productBarcodeEntity)
        }
        productBarcodeEntity.endOn = DateTimes.Offset.Now.organization()
        return productBarcodeMapper.toResponseDto(productBarcodeRepository.save(productBarcodeEntity))
    }

    private fun saveNew(orgProductId: UUID, barcodeValues: List<String>): List<ProductBarcodeResponseDto> {
        val productBarcodeEntities = barcodeValues.map { barcodeValue ->
            productBarcodeMapper.toEntity(
                ProductBarcodeInsertDto(
                    orgProductId = orgProductId,
                    barcodeValue = barcodeValue,
                    barcodeType = BarcodeType.requiredForBarcodeValue(barcodeValue)
                )
            )
        }
        return productBarcodeRepository.saveAll(productBarcodeEntities).map { productBarcodeMapper.toResponseDto(it) }
    }

    companion object {
        private val ACTIVE_BEFORE_EXPIRED_THEN_OLDEST_FIRST = compareBy<ProductBarcodeEntity>(
            { productBarcodeEntity -> productBarcodeEntity.endOn != null },
            { productBarcodeEntity -> productBarcodeEntity.createdOn }
        )
    }
}
