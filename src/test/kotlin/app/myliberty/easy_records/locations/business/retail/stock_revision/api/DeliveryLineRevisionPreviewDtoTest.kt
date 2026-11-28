package app.myliberty.easy_records.locations.business.retail.stock_revision.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DeliveryLineRevisionPreviewDtoTest {

    private fun item(severity: RevisionPreviewSeverity) = RevisionPreviewItemDto(
        severity = severity, documentReference = "SAL000001", description = "A sale", effect = "Its cost changes"
    )

    private fun preview(vararg severities: RevisionPreviewSeverity) = DeliveryLineRevisionPreviewDto(
        revisedDeliveryLineReferenceNumber = "DLL000001",
        changeSummary = "Quantity 10 to 6",
        transactions = severities.map(::item),
        guidance = emptyList(),
        ledgerEntries = emptyList(),
    )

    @Test
    fun `each severity is counted on its own and any blocking item blocks the save`() {
        val preview = preview(
            RevisionPreviewSeverity.BLOCKS_SAVE,
            RevisionPreviewSeverity.BLOCKS_SAVE,
            RevisionPreviewSeverity.WARNING,
            RevisionPreviewSeverity.NOTE,
        )

        assertEquals(2, preview.blocksSaveCount)
        assertEquals(1, preview.warningCount)
        assertTrue(preview.blocksSave)
    }

    @Test
    fun `warnings and notes alone do not block the save`() {
        val preview = preview(RevisionPreviewSeverity.WARNING, RevisionPreviewSeverity.NOTE)

        assertEquals(0, preview.blocksSaveCount)
        assertFalse(preview.blocksSave)
    }

    @Test
    fun `a preview with nothing affected blocks nothing`() {
        val preview = preview()

        assertEquals(0, preview.warningCount)
        assertFalse(preview.blocksSave)
    }
}
