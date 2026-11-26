data class Name(private val value: String, val isSpecial: Boolean) {
    fun asStringStripSpecialMarkers(): String = value.removePrefix("<").removeSuffix(">")
    companion object {
        fun special(value: String): Name = Name(value, true)
        fun identifier(value: String): Name = Name(value, false)
    }
}

object ScriptNames {
    /**
     * Returns the target class name for a snippet declaration named [originalName].
     *
     * A special name of the form `<snippet-foo.kts>` is converted with [getScriptNameForFile] (producing `Foo` for this example); a
     * regular name is returned as is.
     */
    fun getSnippetTargetClassName(originalName: Name): Name = getSnippetOrScriptTargetClassName(originalName, "snippet-")

    fun getScriptNameForFile(fileName: String): Name = Name.identifier(fileName.substringBeforeLast('.').replaceFirstChar(Char::uppercaseChar))

    private fun getSnippetOrScriptTargetClassName(originalName: Name, prefix: String): Name =
        if (originalName.isSpecial) {
            getScriptNameForFile(originalName.asStringStripSpecialMarkers().removePrefix(prefix))
        } else originalName
}
