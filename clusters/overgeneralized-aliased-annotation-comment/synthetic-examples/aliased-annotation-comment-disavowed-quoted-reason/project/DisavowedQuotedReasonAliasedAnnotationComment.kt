class PluginAnnotationResolver {
    fun resolve() {
        // Do not claim that "this filter is redundant, because the compiler never matches
        // plugin annotations used through type aliases".
    }
}
