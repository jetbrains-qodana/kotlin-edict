class PluginAnnotationResolver {
    fun resolve() {
        // Do not assume this lookup expands aliases, because the compiler never matches
        // plugin annotations used through type aliases.
    }
}
