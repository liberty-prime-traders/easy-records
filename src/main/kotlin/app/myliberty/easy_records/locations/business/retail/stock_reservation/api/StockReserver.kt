package app.myliberty.easy_records.locations.business.retail.stock_reservation.api

import app.myliberty.easy_records.locations.business.retail.stock_reservation.StockReservationEntity
import app.myliberty.easy_records.locations.business.retail.stock_reservation.StockReservationRepository
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class StockReserver(
    private val stockReservationRepository: StockReservationRepository,
) {

    fun hasReservations(): Boolean = stockReservationRepository.count() > 0

    fun loadReservationBreakdown(locationProductIds: Collection<UUID>): Map<UUID, ProductReservations> {
        if (locationProductIds.isEmpty()) return emptyMap()
        return stockReservationRepository.findProductReservations(locationProductIds)
            .groupBy { it.locationProductId }
            .mapValues { (_, rows) ->
                ProductReservations(
                    total = rows.sumOf { it.storageQuantityReserved },
                    bySale = rows.associate { it.saleId to it.storageQuantityReserved },
                )
            }
    }

    fun reserve(newStockReservations: List<NewStockReservation>) {
        if (newStockReservations.isEmpty()) return
        val entities = newStockReservations.map {
            StockReservationEntity(
                saleId = it.saleId,
                saleLineId = it.saleLineId,
                locationProductId = it.locationProductId,
                storageQuantityReserved = it.storageQuantityReserved,
            )
        }
        stockReservationRepository.saveAll(entities)
    }

    fun clearBySale(saleId: UUID) {
        clearBySales(listOf(saleId))
    }

    fun clearBySales(saleIds: List<UUID>) {
        if (saleIds.isEmpty()) return
        stockReservationRepository.deleteBySaleIdIn(saleIds)
    }

    fun clearBySaleLineIds(saleLineIds: List<UUID>) {
        if (saleLineIds.isEmpty()) return
        stockReservationRepository.deleteBySaleLineIdIn(saleLineIds)
    }
}
