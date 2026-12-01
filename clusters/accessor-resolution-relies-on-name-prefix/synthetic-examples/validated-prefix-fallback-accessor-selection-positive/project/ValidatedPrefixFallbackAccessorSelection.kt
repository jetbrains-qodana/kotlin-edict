private class AccessorSignature(val shortName: String)
private class Function
private class Property(val getter: Function?, val setter: Function?)

private fun selectAccessor(signature: AccessorSignature, property: Property): Function? =
    when {
        signature.shortName.startsWith("<get-") -> property.getter
        signature.shortName.startsWith("<set-") -> property.setter
        else -> null
    }
