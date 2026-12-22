package app.myliberty.easy_records.util

import java.time.LocalDate

enum class MessageBlockType { TEXT, LIST }

enum class MessagePartModifier { BOLD, ITALICS, ERROR, SHORT_DATE, MEDIUM_DATE, LONG_DATE, FULL_DATE }

data class MessagePart(val message: String, val modifiers: List<MessagePartModifier> = emptyList()) {

    companion object {
        fun plain(message: String) = MessagePart(message)

        fun bold(message: String) = MessagePart(message, listOf(MessagePartModifier.BOLD))

        fun italic(message: String) = MessagePart(message, listOf(MessagePartModifier.ITALICS))

        fun boldDate(date: LocalDate, dateFormat: MessagePartModifier = MessagePartModifier.MEDIUM_DATE) =
            MessagePart(date.toString(), listOf(MessagePartModifier.BOLD, dateFormat))
    }
}

data class MessageBlock(
    val type: MessageBlockType,
    val parts: List<MessagePart>,
    val heading: String? = null
) {

    companion object {
        fun text(vararg parts: MessagePart) = MessageBlock(MessageBlockType.TEXT, parts.toList())

        fun text(heading: String, vararg parts: MessagePart) =
            MessageBlock(MessageBlockType.TEXT, parts.toList(), heading)

        fun list(vararg items: MessagePart) = MessageBlock(MessageBlockType.LIST, items.toList())
    }
}

data class MessageGroup(val blocks: List<MessageBlock>)

data class MessageParts(val groups: List<MessageGroup>) {

    // The heading becomes the exception message; the flattened text would put ISO dates in it.
    init {
        require(blocks.any { it.heading != null }) { "A message needs a heading in one of its blocks." }
    }

    private val blocks get() = groups.flatMap { it.blocks }

    fun headline(): String = blocks.firstNotNullOf { it.heading }

    fun flattenToText(): String = blocks.joinToString(" ") { messageBlock ->
        val separator = if (messageBlock.type == MessageBlockType.LIST) ", " else ""
        messageBlock.parts.joinToString(separator) { it.message }
    }

    companion object {
        fun ofBlocks(vararg blocks: MessageBlock) = MessageParts(listOf(MessageGroup(blocks.toList())))

        fun ofGroups(vararg groups: MessageGroup) = MessageParts(groups.toList())
    }
}
