private class IdentifierNormalizer(private var label: String) {
    /** First calls [trimPadding], then calls [foldCase], and finally calls [replaceSpaces]. */
    fun normalize(): String {
        trimPadding()
        foldCase()
        replaceSpaces()
        return label
    }

    private fun trimPadding() {
        label = label.trim()
    }

    private fun foldCase() {
        label = label.lowercase()
    }

    private fun replaceSpaces() {
        label = label.replace(' ', '-')
    }
}
