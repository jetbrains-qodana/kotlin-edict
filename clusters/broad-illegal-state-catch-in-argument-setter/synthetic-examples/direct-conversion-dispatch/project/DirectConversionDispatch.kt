package example

data class CommonCompilerArgument<V>(val id: String)

object CommonCompilerArgumentValueAdapter {
  fun <V> toImpl(value: V): Any = checkNotNull(value) { "Unsupported argument value" }
}

class CommonCompilerArgumentsImpl {
  private var pluginOptions: Any? = null
  private val optionsMap = mutableMapOf<String, Any?>()

  operator fun <V> set(key: CommonCompilerArgument<V>, value: V) {
    when (key.id) {
      "P" -> pluginOptions = CommonCompilerArgumentValueAdapter.toImpl(value)
      else -> optionsMap[key.id] = value
    }
  }
}
