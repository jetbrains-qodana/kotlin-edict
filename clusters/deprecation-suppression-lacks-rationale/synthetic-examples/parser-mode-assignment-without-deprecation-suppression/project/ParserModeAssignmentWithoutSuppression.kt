class CompilerConfigurationKey<T>

class CompilerConfiguration {
    fun <T> put(key: CompilerConfigurationKey<T>, value: T) {}
}

enum class ParserMode {
    LightTree,
}

object CommonConfigurationKeys {
    val PARSER_MODE = CompilerConfigurationKey<ParserMode>()
}

fun CompilerConfiguration.configureParserMode() {
    put(CommonConfigurationKeys.PARSER_MODE, ParserMode.LightTree)
}
