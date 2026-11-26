private const val GETTER_PREFIX = "<get-"

private class AccessorSignature(val shortName: String)
private class Symbol
private class Function(val symbol: Symbol)
private class Property {
    fun getter(): Function? = null
    fun setter(): Function? = null
}

private fun selectAccessor(signature: AccessorSignature, property: Property): Symbol? {
    val isGetter = signature.shortName.startsWith(GETTER_PREFIX)
    return (if (isGetter) property.getter() else property.setter())?.symbol
}