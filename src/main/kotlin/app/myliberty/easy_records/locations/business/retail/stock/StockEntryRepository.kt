package app.myliberty.easy_records.locations.business.retail.stock

import app.myliberty.easy_records.locations.business.retail.stock.api.StockEntryStatus
import app.myliberty.easy_records.organizations.business.retail.stock_item_source.api.StockItemSource
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface StockEntryRepository : JpaRepository<StockEntryEntity, UUID> {

    @Query(
        "SELECT e FROM StockEntryEntity e " +
            "WHERE e.locationProductId IN :locationProductIds " +
            "AND e.storageQuantityRemaining > 0"
    )
    fun findFifoEntriesForProducts(locationProductIds: Collection<UUID>): List<StockEntryEntity>

    @Query(
        "SELECT e.id FROM StockEntryEntity e " +
            "WHERE e.documentReference = :documentReference AND e.detailReference = :detailReference"
    )
    fun findIdsByDocumentAndDetailReference(documentReference: String, detailReference: String): List<UUID>

    @Query(
        "SELECT e.locationProductId AS locationProductId, " +
            "SUM(e.storageQuantityRemaining) AS storageRemainingQuantity " +
            "FROM StockEntryEntity e " +
            "WHERE e.locationProductId IN :locationProductIds " +
            "AND e.storageQuantityRemaining > 0 " +
            "GROUP BY e.locationProductId"
    )
    fun sumRemainingByProducts(locationProductIds: Collection<UUID>): List<StockBalanceProjection>

    @Query(
        "SELECT e FROM StockEntryEntity e " +
            "WHERE e.documentReference IN :documentReferences " +
            "AND e.sourceType = :sourceType " +
            "AND e.status <> :replacedStatus"
    )
    fun findCurrentByDocumentReferences(
        documentReferences: Collection<String>,
        sourceType: StockItemSource,
        replacedStatus: StockEntryStatus,
    ): List<StockEntryEntity>
}
