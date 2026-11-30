package edict.examples.symboltableoptin

@RequiresOptIn
annotation class SymbolTableInternals

class IdSignature(val isPubliclyVisible: Boolean)
class IrClassSymbolImpl(val signature: IdSignature? = null) {
    var privateSignature: IdSignature? = null
}

interface ReferenceSymbolTable {
    fun referenceClass(signature: IdSignature): IrClassSymbolImpl
}

@OptIn(SymbolTableInternals::class)
open class SymbolTable : ReferenceSymbolTable {
    private val classSlice = mutableMapOf<IdSignature, IrClassSymbolImpl>()

    fun declareClassIfNotExists(signature: IdSignature, symbolFactory: () -> IrClassSymbolImpl): IrClassSymbolImpl =
        classSlice.getOrPut(signature, symbolFactory)

    override fun referenceClass(signature: IdSignature): IrClassSymbolImpl {
        return referenceClassImpl(
            signature,
            { IrClassSymbolImpl(signature) },
            { IrClassSymbolImpl().also { it.privateSignature = signature } }
        )
    }

    @SymbolTableInternals
    private fun referenceClassImpl(
        signature: IdSignature,
        publicSymbolFactory: () -> IrClassSymbolImpl,
        privateSymbolFactory: () -> IrClassSymbolImpl,
    ): IrClassSymbolImpl =
        if (signature.isPubliclyVisible) classSlice.getOrPut(signature, publicSymbolFactory) else privateSymbolFactory()
}
