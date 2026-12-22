package app.myliberty.easy_records.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class MessagePartsTest {

    @Test
    fun `text blocks flatten without a separator and blocks flatten with a space`() {
        val messageParts = MessageParts.ofBlocks(
            MessageBlock.text(
                "Heading.",
                MessagePart.plain("Make "),
                MessagePart.bold("Reduced"),
                MessagePart.plain(" the default.")
            ),
            MessageBlock.text(MessagePart.italic("Try again."))
        )

        assertEquals("Make Reduced the default. Try again.", messageParts.flattenToText())
    }

    @Test
    fun `list blocks flatten their items with commas`() {
        val messageParts = MessageParts.ofBlocks(
            MessageBlock.text("Heading.", MessagePart.plain("Missing:")),
            MessageBlock.list(MessagePart.plain("Standard"), MessagePart.plain("Reduced"))
        )

        assertEquals("Missing: Standard, Reduced", messageParts.flattenToText())
    }

    @Test
    fun `headline is the first block heading`() {
        val messageParts = MessageParts.ofBlocks(
            MessageBlock.text(MessagePart.plain("Body.")),
            MessageBlock.text("Second", MessagePart.plain("More.")),
            MessageBlock.text("Third", MessagePart.plain("Last."))
        )

        assertEquals("Second", messageParts.headline())
    }

    @Test
    fun `a message without any heading is refused because the exception message is derived from it`() {
        assertThrows(IllegalArgumentException::class.java) {
            MessageParts.ofBlocks(MessageBlock.text(MessagePart.plain("Body.")))
        }
    }

    @Test
    fun `groups flatten in order`() {
        val messageParts = MessageParts.ofGroups(
            MessageGroup(listOf(MessageBlock.text("Heading.", MessagePart.plain("One.")))),
            MessageGroup(listOf(MessageBlock.text(MessagePart.plain("Two."))))
        )

        assertEquals("One. Two.", messageParts.flattenToText())
    }
}
