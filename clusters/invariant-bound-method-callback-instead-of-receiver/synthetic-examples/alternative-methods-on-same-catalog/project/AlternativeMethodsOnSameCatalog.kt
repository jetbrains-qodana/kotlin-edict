class MessageCatalog(private val current: Map<Int, String>, private val archived: Map<Int, String>) {
    fun currentLabel(id: Int): String? = current[id]
    fun archivedLabel(id: Int): String? = archived[id]
}

private fun lookupValidLabel(id: Int, lookup: (Int) -> String?): String? =
    if (id >= 0) lookup(id) else null

fun resolveLabel(catalog: MessageCatalog, id: Int): String? =
    lookupValidLabel(id, catalog::currentLabel) ?: lookupValidLabel(id, catalog::archivedLabel)
