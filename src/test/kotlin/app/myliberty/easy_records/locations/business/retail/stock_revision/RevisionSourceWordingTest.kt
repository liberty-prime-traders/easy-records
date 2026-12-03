package app.myliberty.easy_records.locations.business.retail.stock_revision

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class RevisionSourceWordingTest {

    @Test
    fun `the delivery wording speaks of the delivery and its line`() {
        val wording = RevisionSourceWording.DELIVERY

        assertEquals("this delivery", wording.thisSource)
        assertEquals("This delivery", wording.thisSourceCapitalized)
        assertEquals("Some of this delivery's stock", wording.someOfItsStock)
        assertEquals("This line cannot be changed.", wording.cannotBeChanged)
    }

    @Test
    fun `the opening stock wording never mentions a delivery as the revised source`() {
        val wording = RevisionSourceWording.OPENING_STOCK

        assertEquals("this opening stock", wording.thisSource)
        assertEquals("This opening stock", wording.thisSourceCapitalized)
        assertEquals("Some of this opening stock", wording.someOfItsStock)
        assertEquals("This opening stock cannot be changed.", wording.cannotBeChanged)
        assertFalse(wording.neverHappened.contains("delivery"))
        assertFalse(wording.someOfItsStock.contains("delivery"))
        assertFalse(wording.cannotBeChanged.contains("line"))
    }
}
