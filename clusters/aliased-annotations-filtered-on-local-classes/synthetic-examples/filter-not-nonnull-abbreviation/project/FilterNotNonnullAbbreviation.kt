private interface FirDeclaration {
    val annotations: List<FirAnnotation>
}

private class FirAnnotation(val annotationTypeRef: FirTypeRef)
private open class FirTypeRef
private class FirResolvedTypeRef(val coneType: ConeType) : FirTypeRef()
private class ConeType(val abbreviatedType: ConeType?)

private fun annotationsOnDeclaration(declaration: FirDeclaration): Set<ConeType> {
    return declaration.annotations
        .asSequence()
        .mapNotNull { it.annotationTypeRef as? FirResolvedTypeRef }
        .filterNot { it.coneType.abbreviatedType != null }
        .map { it.coneType }
        .toSet()
}