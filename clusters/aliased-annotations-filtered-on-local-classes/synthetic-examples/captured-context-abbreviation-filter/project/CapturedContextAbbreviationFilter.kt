private interface FirDeclaration {
    val annotations: List<FirAnnotation>
}

private class FirAnnotation(val annotationTypeRef: FirTypeRef)

private open class FirTypeRef

private class FirResolvedTypeRef(val coneType: ConeType) : FirTypeRef()

private class ConeType(val abbreviatedType: ConeType?)

private fun annotationsForContext(
    declaration: FirDeclaration,
    filterContext: ConeType,
): Set<FirResolvedTypeRef> {
    return declaration.annotations
        .asSequence()
        .mapNotNull { it.annotationTypeRef as? FirResolvedTypeRef }
        .filter { filterContext.abbreviatedType == null }
        .toSet()
}
