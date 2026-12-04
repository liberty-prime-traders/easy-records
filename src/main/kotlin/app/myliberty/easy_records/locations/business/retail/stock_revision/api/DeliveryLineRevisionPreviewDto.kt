package app.myliberty.easy_records.locations.business.retail.stock_revision.api

data class DeliveryLineRevisionPreviewDto(
    val revisedDeliveryLineReferenceNumber: String,
    val changeSummary: String,
    val transactions: List<RevisionPreviewItemDto>,
    val guidance: List<GuidanceParagraphDto>,
    val ledgerEntries: List<RevisionPreviewLedgerEntryDto>,
) {
    val blocksSaveCount: Int = transactions.count { it.severity == RevisionPreviewSeverity.BLOCKS_SAVE }
    val warningCount: Int = transactions.count { it.severity == RevisionPreviewSeverity.WARNING }
    val blocksSave: Boolean = blocksSaveCount > 0
}
