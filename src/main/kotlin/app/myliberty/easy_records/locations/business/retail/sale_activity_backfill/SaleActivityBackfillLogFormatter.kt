package app.myliberty.easy_records.locations.business.retail.sale_activity_backfill

// Short-lived: deleted with the rest of the sale activity backfill once every organization has run it.
object SaleActivityBackfillLogFormatter {

    fun formatLocation(result: SaleActivityBackfillResult, dryRun: Boolean): String {
        val rowsLabel = if (dryRun) "to write (dry run)" else "written"
        return listOf(
            "  Location ................ ${result.locationName}",
            "  Sales without activity .. ${result.saleCount}",
            "  Sales with no history ... ${result.salesWithoutAuditHistoryCount}",
            "  Activity rows $rowsLabel ${result.activityRowCount}",
        ).joinToString("\n")
    }

    fun formatSummary(
        results: List<SaleActivityBackfillResult>,
        failedLocationNames: List<String>,
        dryRun: Boolean,
    ): String {
        val nameWidth = (results.map { it.locationName } + failedLocationNames).maxOfOrNull { it.length } ?: 0
        val resultRows = results.map { result ->
            "  OK      ${result.locationName.padEnd(nameWidth)}  sales=${result.saleCount} " +
                "noHistory=${result.salesWithoutAuditHistoryCount} rows=${result.activityRowCount}"
        }
        val failedRows = failedLocationNames.map { "  FAILED  ${it.padEnd(nameWidth)}  see the error logged above" }
        val modeLabel = if (dryRun) "dry run, nothing written" else "written"
        val header = "  ${results.size + failedLocationNames.size} location(s) ($modeLabel): " +
            "${results.size} complete, ${failedLocationNames.size} failed"
        return buildList {
            add(header)
            addAll(resultRows)
            addAll(failedRows)
        }.joinToString("\n")
    }
}
