@PublishedApi
internal fun optionKey(option: String): String = "option:$option"

inline fun <T> parseOption(option: String, parse: (String) -> T): T = parse(optionKey(option))
