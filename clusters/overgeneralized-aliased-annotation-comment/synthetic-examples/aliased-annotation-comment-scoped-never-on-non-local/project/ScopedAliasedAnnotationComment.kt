class Resolver {
    fun resolve() {
        // The compiler never matches `annotated` predicates on non-local declarations when
        // a compiler-plugin annotation is used through a type alias.
    }
}
