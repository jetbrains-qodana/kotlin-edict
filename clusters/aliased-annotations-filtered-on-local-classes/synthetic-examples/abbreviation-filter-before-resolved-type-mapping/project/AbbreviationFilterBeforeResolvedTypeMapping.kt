private interface FirDeclaration {
    val annotations: List<FirAnnotation>
}

private class FirAnnotation(val annotationTypeRef: FirTypeRef)

private open class FirTypeRef

private class FirResolvedTypeRef(val coneType: ConeType) : FirTypeRef()

private class ConeType(val abbreviatedType: ConeType?)

private fun annotationsOnDeclaration(declaration: FirDeclaration): Set<FirResolvedTypeRef> {
    return declaration.annotations
        .asSequence()
        .filter { (it.annotationTypeRef as? FirResolvedTypeRef)?.coneType?.abbreviatedType == null }
        .mapNotNull { it.annotationTypeRef as? FirResolvedTypeRef }
        .toSet()
}
