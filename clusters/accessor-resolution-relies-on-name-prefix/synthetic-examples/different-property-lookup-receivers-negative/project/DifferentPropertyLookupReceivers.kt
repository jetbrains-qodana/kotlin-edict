private class AccessorSignature(val shortName: String)
private class Function
private class Property(val getter: Function?, val setter: Function?)

private fun selectForwardingAccessor(signature: AccessorSignature, properties: Map<String, Property>): Function? =
    with(properties) {
        if (signature.shortName.startsWith("<get-")) getValue("source").getter else getValue("destination").setter
    }
