private class AccessorSignature(val shortName: String)
private class Function
private class Property(val getter: Function?, val setter: Function?)

private fun selectAccessor(signature: AccessorSignature, property: Property): Function? {
    if (signature.shortName.startsWith("<get-")) return property.getter
    return property.setter
}
