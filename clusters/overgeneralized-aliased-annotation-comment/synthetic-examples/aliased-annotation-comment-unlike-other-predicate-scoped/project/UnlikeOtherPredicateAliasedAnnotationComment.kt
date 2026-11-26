class Resolver {
    fun resolve() {
        // Unlike `metaAnnotated`, `annotated` predicates on non-local declarations never match
        // compiler-plugin annotations used through a type alias.
    }
}
