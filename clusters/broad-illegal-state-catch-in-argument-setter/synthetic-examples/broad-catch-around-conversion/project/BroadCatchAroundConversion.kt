package example

data class CommonCompilerArgument<V>(val id: String)

object CommonCompilerArgumentValueAdapter {
  fun <V> toImpl(value: V): Any = checkNotNull(value) { "Unsupported argument value" }
}

class PropertyAccessor {
  fun set(value: Any) = Unit
}

fun setPropertyByName(accessors: Map<String, PropertyAccessor>, name: String, value: Any) {
  checkNotNull(accessors[name]) { "Unknown argument: $name" }.set(value)
}

class CommonCompilerArgumentsImpl {
  private val propertyAccessMap = mapOf<String, PropertyAccessor>()
  private val optionsMap = mutableMapOf<String, Any?>()

  operator fun <V> set(key: CommonCompilerArgument<V>, value: V) {
    try { setPropertyByName(propertyAccessMap, key.id, CommonCompilerArgumentValueAdapter.toImpl(value)) } catch (_: IllegalStateException) { optionsMap[key.id] = value }
  }
}
