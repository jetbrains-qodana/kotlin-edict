class PrivateLabelCatalog(private val labels: Map<Int, String>) {
    fun findLabel(id: Int, fallback: PrivateLabelCatalog): String? =
        lookupValidLabel(id, this::readLabel) ?: lookupValidLabel(id, fallback::readLabel)

    private fun lookupValidLabel(id: Int, lookup: (Int) -> String?): String? =
        if (id >= 0) lookup(id) else null

    private fun readLabel(id: Int): String? = labels[id]
}
