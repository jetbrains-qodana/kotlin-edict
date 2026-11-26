class ExampleSequence<T>

fun <T> List<T>.asSequence(): ExampleSequence<T> = ExampleSequence()
fun <T, R> ExampleSequence<T>.mapNotNull(transform: (T) -> R?): ExampleSequence<R> = ExampleSequence()
fun <T> ExampleSequence<T>.filter(predicate: (T) -> Boolean): ExampleSequence<T> = this

data class ConeType(val abbreviatedType: String?)
data class FirResolvedTypeRef(val coneType: ConeType)
data class FirAnnotation(val annotationTypeRef: Any?)
class FirDeclaration(val annotations: List<FirAnnotation>)

fun annotationsOnDeclaration(declaration: FirDeclaration) {
    declaration.annotations
        .asSequence()
        .mapNotNull { it.annotationTypeRef as? FirResolvedTypeRef }
        // The compiler collects plugin annotations at the COMPILER_REQUIRED_ANNOTATIONS phase, where type aliases are not expanded,
        // so it never matches a plugin annotation used through a type alias (KT-69777)
        .filter { it.coneType.abbreviatedType == null }
}
