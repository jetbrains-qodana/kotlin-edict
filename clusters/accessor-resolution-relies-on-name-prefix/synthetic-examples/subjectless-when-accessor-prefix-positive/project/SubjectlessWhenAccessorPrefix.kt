private const val GETTER_PREFIX = "<get-"

private class AccessorSignature(val shortName: String)
private class Function
private class Property(val getter: Function?, val setter: Function?)

private fun selectAccessor(signature: AccessorSignature, property: Property): Function? {
    return when {
        signature.shortName.startsWith(GETTER_PREFIX) -> property.getter
        else -> property.setter
    }
}