package app.myliberty.easy_records.locations.business.retail.stock_revision.api

data class RevisionPreviewLedgerEntryDto(
    val source: String,
    val description: String,
    val lines: List<RevisionPreviewLedgerLineDto>,
)
