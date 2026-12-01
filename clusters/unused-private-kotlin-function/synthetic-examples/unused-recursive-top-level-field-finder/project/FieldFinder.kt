private fun findErrors(current: Any, currentClass: Class<*> = current::class.java): Any? {
    return try {
        currentClass.getDeclaredField("errors").also { it.isAccessible = true }.get(current)
    } catch (_: Exception) {
        null
    } ?: try {
        currentClass.superclass?.let { superClass ->
            findErrors(current, superClass)
        }
    } catch (_: Exception) {
        null
    }
}
