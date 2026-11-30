package org.jetbrains.kotlin.backend.common.serialization

import org.jetbrains.kotlin.backend.common.serialization.encodings.BinarySymbolData
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.IrProvider
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.symbols.IrFileSymbol
import org.jetbrains.kotlin.ir.symbols.IrSymbol
import org.jetbrains.kotlin.ir.util.IdSignature
import org.jetbrains.kotlin.ir.util.SymbolTable
import org.jetbrains.kotlin.library.KotlinLibrary

abstract class KotlinIrLinker(
    val symbolTable: SymbolTable,
    private val friendModules: Map<KotlinLibrary, Collection<KotlinLibrary>>,
    val errorCallback: (String) -> Unit,
    val deserializedSymbolPostProcessor: (IrSymbol, IdSignature, IrFileSymbol) -> IrSymbol = { symbol, _, _ -> symbol },
) : IrProvider {
    private var finished = false

    override fun getDeclaration(symbol: IrSymbol): IrDeclaration? = deserializeOrResolveDeclaration(symbol)

    fun getSymbolAndPutIntoQueue(signature: IdSignature, kind: BinarySymbolData.SymbolKind): IrSymbol? {
        val moduleDeserializer = resolveModuleDeserializer(signature) ?: return null
        return moduleDeserializer.tryDeserializeIrSymbol(signature, kind).also {
            if (finished) deserializeAllReachableTopLevels()
        }
    }

    fun finalizeIrLinkage(irBuiltIns: IrBuiltIns) {
        finished = true
    }

    private fun resolveModuleDeserializer(idSignature: IdSignature): IrModuleDeserializer? = error("Stub")
    private fun deserializeOrResolveDeclaration(symbol: IrSymbol): IrDeclaration? = error("Stub")
    fun deserializeAllReachableTopLevels(): Unit = error("Stub")
}

abstract class IrModuleDeserializer {
    abstract fun tryDeserializeIrSymbol(signature: IdSignature, symbolKind: BinarySymbolData.SymbolKind): IrSymbol?
}
