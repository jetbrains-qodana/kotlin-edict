private data class FqName(val value: String)
private data class Name(val value: String)

private data class FirVariableSymbol(val constantValue: Any?)

private class SymbolProvider(
    private val properties: Map<Pair<FqName, Name>, List<FirVariableSymbol>>,
) {
    fun getTopLevelPropertySymbols(packageName: FqName, propertyName: Name): List<FirVariableSymbol> =
        properties[packageName to propertyName].orEmpty()
}

private class FirSession(val nullableSymbolProvider: SymbolProvider?)

private fun FirVariableSymbol.tryExtractConstantValue(session: FirSession): Any? = constantValue

private fun FirSession.tryResolveAsTopLevel(
    qualifierPackage: FqName,
    propertyName: Name,
): Any? {
    val provider = nullableSymbolProvider ?: return null
    for (symbol in provider.getTopLevelPropertySymbols(qualifierPackage, propertyName)) {
        symbol.tryExtractConstantValue(this)?.let { return it }
    }
    return null
}

private fun FirSession.resolveExternalFieldValue(
    classQualifier: String?,
    fieldName: String,
    currentPackage: FqName,
): Any? {
    if (classQualifier == null) return null
    val propertyName = Name(fieldName)
    val lastDotIndex = classQualifier.lastIndexOf('.')
    val qualifierPackage = if (lastDotIndex == -1) currentPackage else FqName(classQualifier.substring(0, lastDotIndex))

    tryResolveAsTopLevel(qualifierPackage, propertyName)?.let { return it }
    return null
}