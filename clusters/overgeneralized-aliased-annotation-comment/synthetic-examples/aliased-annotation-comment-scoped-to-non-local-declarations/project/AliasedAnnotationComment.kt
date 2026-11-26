open class FirDeclaration

class FirClass(val isLocal: Boolean) : FirDeclaration()

fun annotationsOnDeclaration(declaration: FirDeclaration) {
    // The compiler matches `annotated` predicates on non-local declarations against the plugin annotations collected
    // at the COMPILER_REQUIRED_ANNOTATIONS phase, where type aliases are not expanded, so an annotation used through
    // a type alias doesn't match there (KT-69777). Local classes are matched against their resolved annotations instead,
    // which see through type aliases (see `FirPredicateBasedProviderImpl.matchWith`)
    val includeAliasedAnnotations = declaration is FirClass && declaration.isLocal
    if (includeAliasedAnnotations) return
}
