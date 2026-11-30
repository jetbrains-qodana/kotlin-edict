class IrParcelSerializerFactory(private val symbols: ParcelSymbols) {
    private val iBinderListSerializer = IrSimpleParcelSerializer()

    val iBinderPersistentListSerializer by lazy {
        iBinderListSerializer.convertDeserializedToPersistent(symbols.kotlinIterableToPersistentListExtension, listOf(symbols.androidOsIBinder.defaultType))
    }
}

class IrSimpleParcelSerializer {
    fun convertDeserializedToPersistent(extension: String, typeArguments: List<String>): String =
        "$extension<${typeArguments.joinToString()}>"
}

class ParcelSymbols(
    val kotlinIterableToPersistentListExtension: String,
    val androidOsIBinder: ParcelType,
)

class ParcelType(val defaultType: String)
