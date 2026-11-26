enum class ParserMode { LightTree }

class ConfigurationKey<T>

object CommonConfigurationKeys {
    val PARSER_MODE = ConfigurationKey<ParserMode>()
}

class CompilerConfiguration {
    fun <T> put(key: ConfigurationKey<T>, value: T) = Unit
}

fun CompilerConfiguration.configure() {
    put(CommonConfigurationKeys.PARSER_MODE, @Suppress("DEPRECATION") ParserMode.LightTree)
}
