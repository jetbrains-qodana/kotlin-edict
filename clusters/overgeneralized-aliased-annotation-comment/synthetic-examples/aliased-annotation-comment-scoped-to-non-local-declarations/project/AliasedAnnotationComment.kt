data class FqName(val value: String)
typealias AnnotationFqn = FqName
class ClassId(private val fqName: FqName) {
    fun asSingleFqName(): FqName = fqName
}

class ConeKotlinType(val abbreviatedType: ConeKotlinType?, val classId: ClassId?)
abstract class FirTypeRef
class FirResolvedTypeRef(val coneType: ConeKotlinType) : FirTypeRef()
class FirAnnotation(val annotationTypeRef: FirTypeRef)
interface KtAnnotated
abstract class FirDeclaration {
    abstract val annotations: List<FirAnnotation>
    abstract val psi: Any?
}
sealed class FirClass : FirDeclaration() {
    abstract val isLocal: Boolean
}
interface KotlinAnnotationsResolver {
    fun annotationsOnDeclaration(declaration: KtAnnotated): Set<ClassId>
}

class LLFirIdePredicateBasedProvider(private val annotationsResolver: KotlinAnnotationsResolver) {
    private fun annotationsOnDeclaration(declaration: FirDeclaration): Set<AnnotationFqn> {
        if (declaration.annotations.isEmpty()) return emptySet()

        // The compiler matches `annotated` predicates on non-local declarations against the plugin annotations collected
        // at the COMPILER_REQUIRED_ANNOTATIONS phase, where type aliases are not expanded, so an annotation used through
        // a type alias doesn't match there (KT-69777). Local classes are matched against their resolved annotations instead,
        // which see through type aliases (see `FirPredicateBasedProviderImpl.matchWith`)
        val includeAliasedAnnotations = declaration is FirClass && declaration.isLocal

        val firResolvedAnnotations = declaration.annotations
            .asSequence()
            .mapNotNull { it.annotationTypeRef as? FirResolvedTypeRef }
            .filter { includeAliasedAnnotations || it.coneType.abbreviatedType == null }
            .mapNotNull { it.coneType.classId }
            .map { it.asSingleFqName() }
            .toSet()

        if (firResolvedAnnotations.isNotEmpty()) return firResolvedAnnotations

        val psiDeclaration = declaration.psi as? KtAnnotated ?: return emptySet()
        val psiAnnotations = annotationsResolver.annotationsOnDeclaration(psiDeclaration)

        return psiAnnotations.map { it.asSingleFqName() }.toSet()
    }
}
