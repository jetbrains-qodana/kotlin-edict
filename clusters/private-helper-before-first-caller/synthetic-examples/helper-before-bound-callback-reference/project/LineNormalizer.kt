class LineNormalizer {
    private fun normalizeLine(line: String): String = line.trim()

    fun normalizeLines(lines: List<String>): List<String> = lines.map(this::normalizeLine)
}
