class Resolver {
    fun resolve() {
        // On non-local declarations, `annotated` predicates never match
        // compiler-plugin annotations used through a type alias.
    }
}
