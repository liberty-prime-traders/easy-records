package app.myliberty.easy_records.locations.business.retail.stock_revision

// The words a preview uses for the revised source and for the other layers its consumers fall back on.
data class RevisionSourceWording(
    val thisSource: String,
    val otherSources: String,
    val overstatedCause: String,
    val unrecordedCause: String,
    val neverHappened: String,
    val cannotBeChanged: String,
    val someOfItsStock: String,
) {
    val thisSourceCapitalized: String = thisSource.replaceFirstChar { it.uppercase() }

    companion object {
        val DELIVERY = RevisionSourceWording(
            thisSource = "this delivery",
            otherSources = "other deliveries",
            overstatedCause = "• You received more than you have entered: check the delivery note and enter the real quantity.",
            unrecordedCause = "• There was stock that came from another delivery that was never recorded:" +
                " record that delivery first so it can cover the stranded sales.",
            neverHappened = "If this delivery never happened, the sales above must be voided first.",
            cannotBeChanged = "This line cannot be changed.",
            someOfItsStock = "Some of this delivery's stock",
        )
        val OPENING_STOCK = RevisionSourceWording(
            thisSource = "this opening stock",
            otherSources = "other stock",
            overstatedCause = "• You counted more than you had: check the stock count and enter the real quantity.",
            unrecordedCause = "• There was stock that came in through a delivery that was never recorded:" +
                " record that delivery first so it can cover the stranded sales.",
            neverHappened = "If this stock was never there, the sales above must be voided first.",
            cannotBeChanged = "This opening stock cannot be changed.",
            someOfItsStock = "Some of this opening stock",
        )
    }
}
