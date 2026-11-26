private interface FirDeclaration {
    val annotations: List<FirAnnotation>
}

private class FirAnnotation(val annotationTypeRef: FirTypeRef)
private open class FirTypeRef
private class FirResolvedTypeRef(val coneType: ConeType) : FirTypeRef()
private class ConeType(
    val abbreviatedType: ConeType?,
    val isInvalid: Boolean,
)

private fun annotationsOnDeclaration(declaration: FirDeclaration): Set<ConeType> {
    return declaration.annotations
        .asSequence()
        .mapNotNull { it.annotationTypeRef as? FirResolvedTypeRef }
        .filterNot { annotation ->
            annotation.coneType.isInvalid || annotation.coneType.abbreviatedType != null
        }
        .map { it.coneType }
        .toSet()
}