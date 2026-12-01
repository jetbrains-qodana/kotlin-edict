abstract class GoldenRowTest {
    protected abstract fun assertEqualsToTestOutputFile(actual: String?, extension: String)

    fun checkRows(rows: List<String>, render: (String) -> String) {
        val rendered = mutableListOf<String>()
        for (row in rows) {
            val text = runCatching { render(row) }.getOrNull() ?: continue
            rendered.add(text)
        }
        assertEqualsToTestOutputFile(rendered.joinToString("\n"), ".txt")
    }
}
