private const val DEFAULT_PROPERTY_KEY = "default"

private class AccessorSignature(val shortName: String)
private class Function
private class Property(val getter: Function?, val setter: Function?)

private fun selectAccessor(signature: AccessorSignature, properties: Map<String, Property>): Function? =
    with(properties) {
        if (signature.shortName.startsWith("<get-")) getValue(DEFAULT_PROPERTY_KEY).getter else getValue(DEFAULT_PROPERTY_KEY).setter
    }
