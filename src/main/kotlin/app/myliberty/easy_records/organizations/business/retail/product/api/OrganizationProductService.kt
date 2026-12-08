package app.myliberty.easy_records.organizations.business.retail.product.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.messaging.kafka.catalog.CatalogEventHandler
import app.myliberty.easy_records.organizations.business.retail.product.OrganizationProductCache
import app.myliberty.easy_records.organizations.business.retail.product.OrganizationProductDto
import app.myliberty.easy_records.organizations.business.retail.product.OrganizationProductMapper
import app.myliberty.easy_records.organizations.business.retail.product.OrganizationProductValidator
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeService
import app.myliberty.easy_records.organizations.business.retail.product_tag.api.ProductTagService
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueFetcher
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import app.myliberty.easy_records.util.model.TableName
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema
class OrganizationProductService(
    private val organizationProductMapper: OrganizationProductMapper,
    private val organizationProductCache: OrganizationProductCache,
    private val organizationProductDataFetcher: OrganizationProductDataFetcher,
    private val organizationProductValidator: OrganizationProductValidator,
    private val productTagService: ProductTagService,
    private val catalogEventHandler: CatalogEventHandler,
    private val unitValueFetcher: UnitValueFetcher,
    private val productBarcodeService: ProductBarcodeService
) {

    fun bulkCreateValidatedList(insertDtos: List<OrganizationProductInsertDto>): List<OrganizationProductResponseDto> {
        if (insertDtos.isEmpty()) return emptyList()
        val entities = insertDtos.map { organizationProductMapper.toEntity(it) }
        val saved = organizationProductCache.saveAll(entities)
        return saved.map { organizationProductMapper.toDomainDto(it) }.map { dto ->
            catalogEventHandler.publish(TableName.PRODUCT, dto.id)
            organizationProductMapper.toResponseDto(dto, unitValueFetcher.requiredUnitName(dto.baseUnitId))
        }
    }

    fun createProduct(productInsertDto: OrganizationProductInsertDto): OrganizationProductResponseDto {
        organizationProductValidator.validateProductInsert(productInsertDto)
        val savedDto = insertProduct(productInsertDto)
        return organizationProductMapper.toResponseDto(savedDto, unitValueFetcher.requiredUnitName(savedDto.baseUnitId))
    }

    fun createProductWithBarcodes(
        productWithBarcodesInsertDto: OrganizationProductWithBarcodesInsertDto
    ): OrganizationProductResponseDto {
        val productInsertDto = productWithBarcodesInsertDto.toProductInsertDto()
        organizationProductValidator.validateProductInsert(productInsertDto)
        val savedDto = insertProduct(productInsertDto)
        val createdBarcodes =
            productBarcodeService.registerBarcodesOfNewProduct(savedDto.id, productWithBarcodesInsertDto.barcodeValues)
        return organizationProductMapper.toResponseDto(savedDto, unitValueFetcher.requiredUnitName(savedDto.baseUnitId))
            .copy(persistedBarcodes = createdBarcodes)
    }

    private fun insertProduct(productInsertDto: OrganizationProductInsertDto): OrganizationProductDto {
        val savedDto = organizationProductCache.create(productInsertDto)
        productTagService.manageProductTags(
            orgProductId = savedDto.id,
            tagsToAdd = productInsertDto.tagsToAdd
        )
        catalogEventHandler.publish(TableName.PRODUCT, savedDto.id)
        return savedDto
    }

    fun updateProduct(productUpdateDto: OrganizationProductUpdateDto): OrganizationProductResponseDto {
        val existingProductDto = organizationProductDataFetcher.findProductDtoById(productUpdateDto.id)
            ?: throw UpdatingNonExistingRecordException()
        organizationProductValidator.validateProductUpdate(productUpdateDto)
        val updatedProductDto = productUpdateDto.applyTo(existingProductDto)
        val savedDto = organizationProductCache.save(updatedProductDto)
        productTagService.manageProductTags(
            orgProductId = productUpdateDto.id,
            tagsToAdd = productUpdateDto.tagsToAdd,
            tagsToRemove = productUpdateDto.tagsToRemove
        )
        catalogEventHandler.publish(TableName.PRODUCT, savedDto.id)
        return organizationProductMapper.toResponseDto(savedDto, unitValueFetcher.requiredUnitName(savedDto.baseUnitId))
    }

    fun deactivateProduct(orgProductId: UUID): OrganizationProductResponseDto {
        val organizationProductDto = organizationProductDataFetcher.findProductDtoById(orgProductId)
            ?: throw UpdatingNonExistingRecordException()
        return updateStatus(organizationProductDto, ProductStatus.DISCONTINUED)
    }

    fun reactivateProduct(orgProductId: UUID): OrganizationProductResponseDto {
        val organizationProductDto = organizationProductDataFetcher.findProductDtoById(orgProductId)
            ?: throw UpdatingNonExistingRecordException()
        return updateStatus(organizationProductDto, ProductStatus.ACTIVE)
    }

    private fun updateStatus(productDto: OrganizationProductDto, status: ProductStatus): OrganizationProductResponseDto {
        val updated = productDto.copy(status = status)
        val savedDto = organizationProductCache.save(updated)
        catalogEventHandler.publish(TableName.PRODUCT, savedDto.id)
        return organizationProductMapper.toResponseDto(savedDto, unitValueFetcher.requiredUnitName(savedDto.baseUnitId))
    }
}
