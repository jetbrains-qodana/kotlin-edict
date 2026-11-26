private sealed interface Signature
private data class PropertySignature(val id: String) : Signature
private data class AccessorSignature(
    val propertySignature: PropertySignature,
    val accessorId: String,
) : Signature

private class Symbol
private class Function(val signature: Signature, val symbol: Symbol)
private class Property(val getter: Function?, val setter: Function?)
private class PropertySymbol(val owner: Property)

private fun List<Function>.matching(signature: Signature): Function? =
    singleOrNull { it.signature == signature }

private class Resolver {
    private fun findProperty(signature: PropertySignature): PropertySymbol? = null

    fun findFunction(signature: Signature): Symbol? {
        if (signature is AccessorSignature) {
            val property = findProperty(signature.propertySignature)?.owner ?: return null
            return listOfNotNull(property.getter, property.setter).matching(signature)?.symbol
        }
        return null
    }
}