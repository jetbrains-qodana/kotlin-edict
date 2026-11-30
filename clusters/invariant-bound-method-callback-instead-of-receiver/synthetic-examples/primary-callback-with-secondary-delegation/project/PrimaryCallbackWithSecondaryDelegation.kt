interface CaptionLabelSource {
    fun labelFor(id: Int): String
}

private class ItemCaption(private val formatLabel: (Int) -> String) {
    constructor(source: CaptionLabelSource) : this(source::labelFor)

    fun title(id: Int): String = "Item: ${formatLabel(id)}"
}

fun regularTitle(source: CaptionLabelSource, id: Int): String = ItemCaption(source).title(id)

fun previewTitle(source: CaptionLabelSource, id: Int): String = ItemCaption(source::labelFor).title(id)
