package org.jetbrains.kotlin.backend.common.serialization

import org.jetbrains.kotlin.backend.common.serialization.encodings.BinarySymbolData
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.IrProvider
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.symbols.IrFileSymbol
import org.jetbrains.kotlin.ir.symbols.IrSymbol
import org.jetbrains.kotlin.ir.util.IdSignature
import org.jetbrains.kotlin.ir.util.SymbolTable

abstract class KotlinIrLinker(
    val symbolTable: SymbolTable,
    val errorCallback: (String) -> Unit,
    val deserializedSymbolPostProcessor: (IrSymbol, IdSignature, IrFileSymbol) -> IrSymbol = { s, _, _ -> s },
) : IrDeserializer {
    private var finished = false

    override fun getDeclaration(symbol: IrSymbol): IrDeclaration? = deserializeOrResolveDeclaration(symbol)

    override fun getSymbolAndPutIntoQueue(signature: IdSignature, kind: IrDeserializer.TopLevelSymbolKind): IrSymbol? {
        val moduleDeserializer = resolveModuleDeserializer(signature) ?: return null
        return moduleDeserializer.tryDeserializeIrSymbol(signature, topLevelKindToSymbolKind(kind)).also {
            if (finished) deserializeAllReachableTopLevels()
        }
    }

    override fun postProcess(irBuiltIns: IrBuiltIns, inOrAfterLinkageStep: Boolean) {
        finished = finished || inOrAfterLinkageStep
    }

    private fun topLevelKindToSymbolKind(kind: IrDeserializer.TopLevelSymbolKind): BinarySymbolData.SymbolKind = when (kind) {
        IrDeserializer.TopLevelSymbolKind.CLASS_SYMBOL -> BinarySymbolData.SymbolKind.CLASS_SYMBOL
        IrDeserializer.TopLevelSymbolKind.PROPERTY_SYMBOL -> BinarySymbolData.SymbolKind.PROPERTY_SYMBOL
        IrDeserializer.TopLevelSymbolKind.FUNCTION_SYMBOL -> BinarySymbolData.SymbolKind.FUNCTION_SYMBOL
        IrDeserializer.TopLevelSymbolKind.TYPEALIAS_SYMBOL -> BinarySymbolData.SymbolKind.TYPEALIAS_SYMBOL
    }

    private fun resolveModuleDeserializer(idSignature: IdSignature): IrModuleDeserializer? = error("Stub")
    private fun deserializeOrResolveDeclaration(symbol: IrSymbol): IrDeclaration? = error("Stub")
    fun deserializeAllReachableTopLevels(): Unit = error("Stub")
}

interface IrDeserializer : IrProvider {
    enum class TopLevelSymbolKind {
        FUNCTION_SYMBOL,
        CLASS_SYMBOL,
        PROPERTY_SYMBOL,
        TYPEALIAS_SYMBOL,
    }

    fun getSymbolAndPutIntoQueue(signature: IdSignature, kind: TopLevelSymbolKind): IrSymbol?

    @Deprecated("Use postProcess(irBuiltIns, inOrAfterLinkageStep) instead", level = DeprecationLevel.ERROR)
    fun postProcess(): Nothing = error("Use postProcess(irBuiltIns, inOrAfterLinkageStep) instead")

    @Deprecated("Use postProcess(irBuiltIns, inOrAfterLinkageStep) instead", level = DeprecationLevel.ERROR)
    fun postProcess(inOrAfterLinkageStep: Boolean): Nothing = error("Use postProcess(irBuiltIns, inOrAfterLinkageStep) instead")

    fun postProcess(irBuiltIns: IrBuiltIns, inOrAfterLinkageStep: Boolean)
}

abstract class IrModuleDeserializer {
    abstract fun tryDeserializeIrSymbol(signature: IdSignature, symbolKind: BinarySymbolData.SymbolKind): IrSymbol?
}
