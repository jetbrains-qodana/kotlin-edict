class SourceSetTree private constructor(val name: String) {
    @Deprecated("Use KotlinSourceSetTree instead", level = DeprecationLevel.ERROR)
    @Suppress("DEPRECATION_ERROR")
    companion object {
        val main = SourceSetTree("main")
    }
}
