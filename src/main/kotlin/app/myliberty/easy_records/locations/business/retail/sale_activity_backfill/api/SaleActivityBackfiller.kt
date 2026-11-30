package app.myliberty.easy_records.locations.business.retail.sale_activity_backfill.api

import app.myliberty.easy_records.configuration.session.ServiceAccountContext
import app.myliberty.easy_records.configuration.session.withLocationSession
import app.myliberty.easy_records.locations.business.retail.sale_activity_backfill.LocationSaleActivityBackfiller
import app.myliberty.easy_records.locations.business.retail.sale_activity_backfill.SaleActivityBackfillLogFormatter
import app.myliberty.easy_records.locations.business.retail.sale_activity_backfill.SaleActivityBackfillResult
import app.myliberty.easy_records.organizations.business.core.location.api.LocationDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.util.async.AsyncExecutor
import app.myliberty.easy_records.util.enums.ServiceAccount
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.util.UUID

// Short-lived: deleted with the rest of the sale activity backfill once every organization has run it.
@Service
class SaleActivityBackfiller(
    private val locationService: LocationService,
    private val locationSaleActivityBackfiller: LocationSaleActivityBackfiller,
    private val asyncExecutor: AsyncExecutor,
) {

    private val log = LoggerFactory.getLogger(javaClass)

    fun startBackfillAllLocations() {
        asyncExecutor.execute {
            ServiceAccountContext.runWithServiceAccount(ServiceAccount.RECORD_INITIALIZER) {
                backfillAllLocations(dryRun = false)
            }
        }
    }

    // Runs on the request thread so the counts can be answered; it reads the sales without activity, writes nothing.
    fun previewAllLocations(): SaleActivityBackfillOutcome =
        ServiceAccountContext.runWithServiceAccount<SaleActivityBackfillOutcome>(ServiceAccount.RECORD_INITIALIZER) {
            backfillAllLocations(dryRun = true)
        }

    private fun backfillAllLocations(dryRun: Boolean): SaleActivityBackfillOutcome {
        val locations = locationService.getAllLocationDtos()
        log.info("Sale activity backfill started for {} location(s), dryRun={}", locations.size, dryRun)

        val results = mutableListOf<SaleActivityBackfillResult>()
        val failedLocationNames = mutableListOf<String>()
        locations.forEach { location ->
            try {
                val result = backfillLocation(location, dryRun)
                results.add(result)
                log.info(
                    "Sale activity backfill location finished\n{}",
                    SaleActivityBackfillLogFormatter.formatLocation(result, dryRun)
                )
            } catch (exception: Exception) {
                failedLocationNames.add(location.name!!)
                log.error(
                    "Sale activity backfill FAILED for location '{}'; " +
                        "batches already committed are kept, re-run to resume",
                    location.name, exception
                )
            }
        }

        log.info(
            "Sale activity backfill finished\n{}",
            SaleActivityBackfillLogFormatter.formatSummary(results, failedLocationNames, dryRun)
        )
        return SaleActivityBackfillOutcome(results, failedLocationNames)
    }

    private fun backfillLocation(location: LocationDto, dryRun: Boolean): SaleActivityBackfillResult =
        withLocationSession(location) {
            var saleCount = 0L
            var salesWithoutAuditHistoryCount = 0L
            var activityRowCount = 0L
            var lastSaleId = UUID(0L, 0L)
            while (true) {
                val batch = locationSaleActivityBackfiller.backfillNextBatch(lastSaleId, dryRun) ?: break
                saleCount += batch.saleCount
                salesWithoutAuditHistoryCount += batch.salesWithoutAuditHistoryCount
                activityRowCount += batch.activityRowCount
                lastSaleId = batch.lastSaleId
            }
            SaleActivityBackfillResult(
                locationId = location.id,
                locationName = location.name!!,
                saleCount = saleCount,
                salesWithoutAuditHistoryCount = salesWithoutAuditHistoryCount,
                activityRowCount = activityRowCount,
            )
        }
}
