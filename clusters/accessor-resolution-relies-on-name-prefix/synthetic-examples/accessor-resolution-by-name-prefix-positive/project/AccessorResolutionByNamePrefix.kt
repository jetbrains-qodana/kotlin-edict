private const val GETTER_PREFIX = "<get-"

private sealed interface Signature
private class AccessorSignature(
    val propertySignature: Signature,
    val accessorSignature: CommonSignature,
) : Signature
private class CommonSignature(val shortName: String)

private class Symbol
private class Function(val symbol: Symbol)
private class Property(val getter: Function?, val setter: Function?)
private class PropertySymbol(val owner: Property)

private class Resolver {
    private fun findProperty(signature: Signature): PropertySymbol? = null

    fun findFunction(signature: Signature): Symbol? {
        if (signature is AccessorSignature) {
            val property = findProperty(signature.propertySignature)?.owner ?: return null
            val isGetter = signature.accessorSignature.shortName.startsWith(GETTER_PREFIX)
            return (if (isGetter) property.getter else property.setter)?.symbol
        }
        return null
    }
}