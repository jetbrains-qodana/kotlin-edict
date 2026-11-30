class PluginAnnotationResolver {
    fun resolve() {
        // Plugin annotations used through type aliases are not matched by the compiler's early annotation scan;
        // local classes are matched against their resolved annotations instead.
    }
}
