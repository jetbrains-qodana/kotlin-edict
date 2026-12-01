internal fun formatHeaderName(name: String): String = "header-$name"

fun headerNameFormatter(): (String) -> String = ::formatHeaderName
