private data class FqName(val value: String)
private data class Name(val value: String)

private data class FirVariableSymbol(
    val facadeClassName: String,
    val constantValue: Any?,
)

private class SymbolProvider(
    private val properties: Map<Pair<FqName, Name>, List<FirVariableSymbol>>,
) {
    fun getTopLevelPropertySymbols(packageName: FqName, propertyName: Name): List<FirVariableSymbol> =
        properties[packageName to propertyName].orEmpty()
}

private class FirSession(val nullableSymbolProvider: SymbolProvider?)

private fun FirVariableSymbol.jvmFacadeClassName(): String = facadeClassName
private fun FirVariableSymbol.tryExtractConstantValue(session: FirSession): Any? = constantValue

private fun FirSession.tryResolveAsTopLevelPropertyValue(
    qualifierPackage: FqName,
    qualifierClassName: String,
    propertyName: Name,
): Any? {
    val provider = nullableSymbolProvider ?: return null
    for (symbol in provider.getTopLevelPropertySymbols(qualifierPackage, propertyName)) {
        if (symbol.jvmFacadeClassName() != qualifierClassName) continue
        symbol.tryExtractConstantValue(this)?.let { return it }
    }
    return null
}