private class AccessorSignature(val shortName: String)
private class Function
private class Property(val getter: Function?, val setter: Function?)

private fun selectAccessor(signature: AccessorSignature, properties: Map<String, Property>, propertyName: String): Function? =
    with(properties) {
        if (signature.shortName.startsWith("<get-")) getValue(propertyName).getter else getValue(propertyName).setter
    }
