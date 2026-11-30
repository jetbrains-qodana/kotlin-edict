class PluginAnnotationResolver {
    fun resolve() {
        // The compiler never matches plugin annotations used through a type alias.
        // This restriction applies only to `annotated` predicates on non-local declarations.
    }
}
