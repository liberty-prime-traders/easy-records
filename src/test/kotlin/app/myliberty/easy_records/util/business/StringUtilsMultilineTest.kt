package app.myliberty.easy_records.util.business

import app.myliberty.easy_records.util.business.mappers.StringQualifier
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.Optional

class StringUtilsMultilineTest {

    @Test
    fun `line breaks stay and spaces collapse within each line`() {
        assertEquals(
            "SAL1 - Deliver Monday\nSAL2 - Pay Friday",
            StringUtils.normalizeMultiline("SAL1 -  Deliver  Monday\nSAL2 -\tPay Friday")
        )
    }

    @Test
    fun `windows and old mac line endings become one line break`() {
        assertEquals("one\ntwo\nthree", StringUtils.normalizeMultiline("one\r\ntwo\rthree"))
    }

    @Test
    fun `leading and trailing blank lines and padding are trimmed`() {
        assertEquals("one\n\ntwo", StringUtils.normalizeMultiline("\n  one  \n\n two \n\n"))
    }

    @Test
    fun `a blank text has no value`() {
        assertNull(StringUtils.getMultilineValueOrNull(" \n \t "))
    }

    @Test
    fun `a notes update keeps its line breaks and an absent update keeps the existing notes`() {
        assertEquals("a\nb", StringUtils.useMultilineIfProvided(Optional.of("a \n b"), "old"))
        assertEquals("old", StringUtils.useMultilineIfProvided(null, "old"))
        assertNull(StringUtils.useMultilineIfProvided(Optional.empty(), "old"))
    }

    @Test
    fun `the ordinary string mapping still collapses line breaks, the notes mapping does not`() {
        assertEquals("a b", StringQualifier.mapString("a\nb"))
        assertEquals("a\nb", StringQualifier.mapMultiline("a\nb"))
    }
}
