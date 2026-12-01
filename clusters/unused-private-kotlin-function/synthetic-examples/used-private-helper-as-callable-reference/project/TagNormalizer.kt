private fun normalizeTag(tag: String): String = tag.trim().lowercase()

fun tagNormalizer(): (String) -> String = ::normalizeTag
