package org.jetbrains.kotlin.backend.common.linkage

import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.IrProvider
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.symbols.IrFileSymbol
import org.jetbrains.kotlin.ir.symbols.IrSymbol
import org.jetbrains.kotlin.ir.util.IdSignature
import org.jetbrains.kotlin.ir.util.SymbolTable
import org.jetbrains.kotlin.library.KotlinLibrary
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.resolve.scopes.MemberScope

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

abstract class KotlinIrLinker(
    val symbolTable: SymbolTable,
    private val friendModules: Map<KotlinLibrary, Collection<KotlinLibrary>>,
    val errorCallback: (String) -> Unit,
    val deserializedSymbolPostProcessor: (IrSymbol, IdSignature, IrFileSymbol) -> IrSymbol = { symbol, _, _ -> symbol },
) : IrDeserializer {
    private var finished = false

    override fun getDeclaration(symbol: IrSymbol): IrDeclaration? = error("Stub")

    override fun getSymbolAndPutIntoQueue(signature: IdSignature, kind: IrDeserializer.TopLevelSymbolKind): IrSymbol? = error("Stub")

    override fun postProcess(irBuiltIns: IrBuiltIns, inOrAfterLinkageStep: Boolean) {
        finished = finished || inOrAfterLinkageStep
    }
}

open class IrPluginContextImpl(val irBuiltIns: IrBuiltIns, val linker: IrProvider) {
    private fun <S : IrSymbol> resolveSymbol(fqName: FqName, referencer: (MemberScope) -> S?): S? {
        val memberScope = resolveMemberScope(fqName) ?: return null
        val symbol = referencer(memberScope) ?: return null
        if (symbol.isBound) return symbol
        linker.getDeclaration(symbol)
        if (linker is IrDeserializer) {
            linker.postProcess(irBuiltIns, inOrAfterLinkageStep = false)
        }
        return symbol
    }

    private fun resolveMemberScope(fqName: FqName): MemberScope? = error("Stub")
}
