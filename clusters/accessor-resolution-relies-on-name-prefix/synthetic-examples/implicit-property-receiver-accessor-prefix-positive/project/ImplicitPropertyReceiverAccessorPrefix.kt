private class AccessorSignature(val shortName: String)
private class Function
private class Property(val getter: Function?, val setter: Function?)

private fun Property.selectAccessor(signature: AccessorSignature): Function? =
    if (signature.shortName.startsWith("<get-")) getter else setter
