class Resolver {
    fun resolve() {
        // Unlike an `annotated` predicate on a non-local declaration, the compiler never matches
        // a compiler-plugin annotation used through a type alias for `metaAnnotated(includeItself = true)`.
    }
}
