private const val GETTER_PREFIX = "<get-"

private class AccessorSignature(val shortName: String)
private class Symbol
private class Function(val symbol: Symbol)
private class Property(val getter: Function?, val setter: Function?)

private fun selectAccessor(signature: AccessorSignature, property: Property): Symbol? {
    return if (signature.shortName.startsWith(GETTER_PREFIX)) {
        property.getter?.symbol
    } else {
        property.setter?.symbol
    }
}