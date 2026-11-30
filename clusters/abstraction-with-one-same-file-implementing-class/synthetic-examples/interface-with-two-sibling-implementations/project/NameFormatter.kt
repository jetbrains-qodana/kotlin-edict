interface NameFormatter {
    fun format(name: String): String
}

class PlainNameFormatter : NameFormatter {
    override fun format(name: String): String = name
}

class BracketedNameFormatter : NameFormatter {
    override fun format(name: String): String = "[$name]"
}
