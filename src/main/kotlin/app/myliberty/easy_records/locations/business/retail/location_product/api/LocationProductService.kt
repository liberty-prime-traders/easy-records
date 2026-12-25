package app.myliberty.easy_records.locations.business.retail.location_product.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductCache
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductDto
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductEnricher
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductMapper
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductRepository
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductValidator
import app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductDataFetcher
import app.myliberty.easy_records.organizations.business.retail.product.api.ProductStatus
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.UnitConversionGraphFacade
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnLocationSchema
class LocationProductService(
    private val locationProductRepository: LocationProductRepository,
    private val locationProductCache: LocationProductCache,
    private val locationProductMapper: LocationProductMapper,
    private val locationProductEnricher: LocationProductEnricher,
    private val organizationProductDataFetcher: OrganizationProductDataFetcher,
    private val unitConversionGraphFacade: UnitConversionGraphFacade,
) {

    @TransactionalOnLocationSchema(readOnly = true)
    fun guardAllActive(ids: Collection<UUID>) {
        val requestedIds = ids.toSet()
        val products = locationProductRepository.findAllById(requestedIds)
        val foundIds = products.map { it.requiredId() }.toSet()
        val hasMissingProduct = foundIds.size != requestedIds.size
        if (hasMissingProduct) throw LibertyGenericException(
            "Some selected products are no longer available. Refresh the product list and choose again."
        )
        val inactive = products.filter { it.status != ProductStatus.ACTIVE }
        if (inactive.isNotEmpty()) throw LibertyGenericException(
            "Inactive products are not allowed: ${inactive.joinToString { "${it.referenceNumber}/${it.productName}" }}"
        )
    }

    fun updateLastPurchaseCosts(lastPurchaseCostUpdateDtos: List<LastPurchaseCostUpdateDto>) {
        val updatesByLocationProductId = lastPurchaseCostUpdateDtos.associateBy { it.locationProductId }
        val products = locationProductRepository.findAllById(updatesByLocationProductId.keys)
        val unitConversionGraph = unitConversionGraphFacade.getOrLoad()
        products.forEach { product ->
            val lastPurchaseCostUpdateDto = updatesByLocationProductId.getValue(product.requiredId())
            val storageUnitsPerBaseUnit = unitConversionGraph.getSizeInRoot(product.baseUnitId)
            product.lastPurchasePrice = lastPurchaseCostUpdateDto.costPerBaseUnit(storageUnitsPerBaseUnit)
        }
        locationProductRepository.saveAll(products)
        locationProductCache.evictAll()
    }

    fun updateDefaultSalePrices(defaultSalePricesByLocationProductId: Map<UUID, Money>) {
        val products = locationProductRepository.findAllById(defaultSalePricesByLocationProductId.keys)
        if (products.size != defaultSalePricesByLocationProductId.size) throw UpdatingNonExistingRecordException()
        products.forEach {
            it.defaultSalePrice = defaultSalePricesByLocationProductId.getValue(it.requiredId()).toBigDecimal()
        }
        locationProductRepository.saveAll(products)
        locationProductCache.evictAll()
    }

    fun updateProduct(locationProductUpdateDto: LocationProductUpdateDto): LocationProductResponseDto {
        val entity = locationProductRepository.findById(locationProductUpdateDto.id).orElseThrow {
            UpdatingNonExistingRecordException()
        }
        LocationProductValidator.validateProductUpdate(locationProductUpdateDto)
        val updated = locationProductUpdateDto.applyTo(locationProductMapper.toDomainDto(entity))
        return convertToResponseDto(locationProductCache.save(updated))
    }

    fun deactivateProduct(locationProductId: UUID): LocationProductResponseDto {
        val entity = locationProductRepository.findById(locationProductId).orElseThrow {
            UpdatingNonExistingRecordException()
        }
        val saved = locationProductCache.save(
            locationProductMapper.toDomainDto(entity).copy(status = ProductStatus.DISCONTINUED)
        )
        return convertToResponseDto(saved)
    }

    fun reactivateProduct(locationProductId: UUID): LocationProductResponseDto {
        val entity = locationProductRepository.findById(locationProductId).orElseThrow {
            UpdatingNonExistingRecordException()
        }
        verifyOrgProductIsActive(entity.orgProductId)
        val saved = locationProductCache.save(
            locationProductMapper.toDomainDto(entity).copy(status = ProductStatus.ACTIVE)
        )
        return convertToResponseDto(saved)
    }

    fun verifyOrgProductIsActive(orgProductId: UUID) {
        if (!organizationProductDataFetcher.isActiveProduct(orgProductId)) {
            throw LibertyGenericException("Cannot reactivate location product: organization product is not active")
        }
    }

    private fun convertToResponseDto(locationProductDto: LocationProductDto): LocationProductResponseDto {
        return locationProductEnricher.convertToResponseDto(listOf(locationProductDto)).first()
    }
}
