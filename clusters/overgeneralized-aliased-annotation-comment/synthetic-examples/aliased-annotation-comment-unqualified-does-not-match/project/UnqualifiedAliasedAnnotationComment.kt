class Resolver {
    fun resolve() {
        // Type aliases are not expanded: the compiler does not match
        // a compiler-plugin annotation used through a type alias.
    }
}
