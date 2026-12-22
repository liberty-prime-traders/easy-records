package app.myliberty.easy_records.locations.business.retail.sale.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.sale.SaleConfirmedHandlerForKafka
import app.myliberty.easy_records.locations.business.retail.sale.SaleEntity
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineEntity
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineCogsEntity
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineCogsRepository
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineRepository
import app.myliberty.easy_records.locations.business.retail.sale.SaleLocker
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineSync
import app.myliberty.easy_records.locations.business.retail.sale.SaleRepository
import app.myliberty.easy_records.locations.business.retail.sale.SaleSaveFinalizer
import app.myliberty.easy_records.locations.business.retail.sale.SaleTaxFinalizer
import app.myliberty.easy_records.locations.business.retail.sale.SaleValidator
import app.myliberty.easy_records.locations.business.retail.sale_adjustment.api.SaleAdjustmentSyncer
import app.myliberty.easy_records.locations.business.retail.stock.api.updater.SaleLineStockRequest
import app.myliberty.easy_records.locations.business.retail.stock.api.updater.SaleStockUpdater
import app.myliberty.easy_records.locations.business.retail.stock_reservation.api.StockReserver
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFiscalPeriodGuard
import app.myliberty.easy_records.util.business.DateTimes
import org.springframework.stereotype.Service
import java.time.OffsetDateTime
import java.util.UUID

@Service
@TransactionalOnLocationSchema
class ConfirmedSalePersister(
    private val saleRepository: SaleRepository,
    private val saleLineRepository: SaleLineRepository,
    private val saleLineCogsRepository: SaleLineCogsRepository,
    private val stockReserver: StockReserver,
    private val saleStockUpdater: SaleStockUpdater,
    private val saleConfirmedHandlerForKafka: SaleConfirmedHandlerForKafka,
    private val saleLocker: SaleLocker,
    private val saleFiscalPeriodGuard: SaleFiscalPeriodGuard,
    private val saleSaveFinalizer: SaleSaveFinalizer,
    private val saleAdjustmentSyncer: SaleAdjustmentSyncer,
    private val saleValidator: SaleValidator,
    private val locationProductDataFetcher: LocationProductDataFetcher,
    private val saleTaxFinalizer: SaleTaxFinalizer,
) {

    fun confirm(saleSaveRequest: SaleSaveRequest): SaleSaveResult {
        SaleValidator.guardNoPreAllocatedReferenceOnConfirm(saleSaveRequest)
        val effectiveDateSold = saleSaveRequest.dateSold ?: DateTimes.Offset.Now.organization()
        SaleValidator.guardDateSoldIsNotFuture(effectiveDateSold)
        saleFiscalPeriodGuard.requireOpenForDate(DateTimes.Local.atOrganizationZone(effectiveDateSold))

        val saleEntity = loadOrCreate(saleSaveRequest, effectiveDateSold)
        saleEntity.contactId = saleSaveRequest.contactId
        saleEntity.soldById = saleSaveRequest.soldById ?: SessionContextProvider.getUserId()
        saleEntity.dateSold = effectiveDateSold
        saleEntity.notes = saleSaveRequest.notes
        saleRepository.save(saleEntity)

        stockReserver.clearBySale(saleEntity.requiredId())
        val retainedSaleAdjustments = saleAdjustmentSyncer.deleteRemoved(saleEntity.requiredId(), saleSaveRequest)
        val lineSyncResult = SaleLineSync.sync(saleEntity, saleSaveRequest, saleLineRepository)
        guardStockAvailability(saleEntity.requiredId(), lineSyncResult.persistedSaleLines)

        saleEntity.status = SaleStatus.CONFIRMED
        val saleUpdateResult = saleSaveFinalizer.finalize(
            saleEntity = saleEntity,
            saleSaveRequest = saleSaveRequest,
            lineSyncResult = lineSyncResult,
            retainedSaleAdjustments = retainedSaleAdjustments,
        )

        consumeStockAndRecordCogs(saleEntity, lineSyncResult.persistedSaleLines)
        saleTaxFinalizer.finalizeTaxForConfirm(saleEntity)
        saleConfirmedHandlerForKafka.publish(saleEntity)

        return SaleSaveResult(
            saleId = saleEntity.requiredId(),
            saleReferenceNumber = saleEntity.requiredReference(),
            newVersion = saleEntity.version,
            saleStatus = saleEntity.status,
            dateSold = saleEntity.dateSold,
            soldById = saleEntity.soldById,
            saleLineIdsByClientKey = lineSyncResult.saleLineIdsByClientKey,
            saleAdjustmentIdsByClientKey = saleUpdateResult.saleAdjustmentIdsByClientKey,
            persistedSalePaymentsByClientKey = saleUpdateResult.persistedSalePaymentsByClientKey,
        )
    }

    private fun guardStockAvailability(saleId: UUID, saleLineEntities: List<SaleLineEntity>) {
        if (saleLineEntities.isEmpty()) return
        val storageQuantitiesByLocationProductId = saleLineEntities.associate { it.locationProductId to it.storageQuantity() }
        val productSummariesByLocationProductId = locationProductDataFetcher
            .findSummaryByIds(storageQuantitiesByLocationProductId.keys)
        saleValidator.guardSufficientStockForSale(saleId, storageQuantitiesByLocationProductId, productSummariesByLocationProductId)
    }

    private fun consumeStockAndRecordCogs(
        saleEntity: SaleEntity,
        saleLineEntities: List<SaleLineEntity>,
    ) {
        val saleLineStockRequests = saleLineEntities.map { saleLineEntity ->
            SaleLineStockRequest(
                saleLineId = saleLineEntity.requiredId(),
                saleLineReferenceNumber = saleLineEntity.requiredReference(),
                locationProductId = saleLineEntity.locationProductId,
                userProvidedQuantity = saleLineEntity.userProvidedQuantity,
                unitId = saleLineEntity.unitId,
                storageUnitsPerUserProvidedUnit = saleLineEntity.storageUnitsPerUserProvidedUnit,
            )
        }

        val consumedCostsBySaleLineId = saleStockUpdater.consumeStock(
            saleLineStockRequests,
            saleEntity.requiredReference()
        ).associateBy { it.saleLineId }
        saleLineEntities.forEach { saleLineEntity ->
            saleLineEntity.cogsTotal = consumedCostsBySaleLineId.getValue(saleLineEntity.requiredId()).cost
        }
        saleLineRepository.saveAll(saleLineEntities)
        saleLineCogsRepository.saveAll(saleLineEntities.map { saleLineEntity ->
            SaleLineCogsEntity(saleLineId = saleLineEntity.requiredId(), cogsTotal = saleLineEntity.cogsTotal!!)
        })
    }

    private fun loadOrCreate(saleSaveRequest: SaleSaveRequest, effectiveDateSold: OffsetDateTime): SaleEntity {
        val saleId = saleSaveRequest.saleId ?: return SaleEntity(
            contactId = saleSaveRequest.contactId,
            soldById = saleSaveRequest.soldById,
            dateSold = effectiveDateSold,
            notes = saleSaveRequest.notes,
            status = SaleStatus.CONFIRMED,
        )
        return saleLocker.loadDraftAtVersion(saleId, saleSaveRequest.expectedVersion)
    }
}
