private interface FirDeclaration {
    val annotations: List<FirAnnotation>
}

private class FirClass(
    override val annotations: List<FirAnnotation>,
    val isLocal: Boolean,
) : FirDeclaration

private class FirAnnotation(val annotationTypeRef: FirTypeRef)
private open class FirTypeRef
private class FirResolvedTypeRef(val coneType: ConeType) : FirTypeRef()
private class ConeType(val abbreviatedType: ConeType?)

private fun annotationsOnDeclaration(declaration: FirDeclaration): Set<ConeType> {
    val includeAliasedAnnotations = declaration is FirClass && declaration.isLocal

    return declaration.annotations
        .asSequence()
        .mapNotNull { it.annotationTypeRef as? FirResolvedTypeRef }
        .filterNot { annotation ->
            if (includeAliasedAnnotations) false else annotation.coneType.abbreviatedType != null
        }
        .map { it.coneType }
        .toSet()
}