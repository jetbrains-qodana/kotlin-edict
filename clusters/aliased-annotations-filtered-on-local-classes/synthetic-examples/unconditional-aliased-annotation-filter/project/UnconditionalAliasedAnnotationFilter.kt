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
    return declaration.annotations
        .asSequence()
        .mapNotNull { it.annotationTypeRef as? FirResolvedTypeRef }
        .filter { it.coneType.abbreviatedType == null }
        .map { it.coneType }
        .toSet()
}
