private class AccessorSignature(val shortName: String)
private class Function
private class Property(val getter: Function?, val setter: Function?)
private class PropertySymbol(val owner: Property)

private fun selectAccessor(signature: AccessorSignature, property: PropertySymbol): Function? =
    if (signature.shortName.startsWith("<get-")) property.owner.getter else property.owner.setter
