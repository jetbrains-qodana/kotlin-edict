package org.jetbrains.kotlin.backend.common.serialization

import org.jetbrains.kotlin.backend.common.linkage.partial.PartialLinkageDiagnostics
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.ir.IrProvider
import org.jetbrains.kotlin.ir.symbols.IrFileSymbol
import org.jetbrains.kotlin.ir.symbols.IrSymbol
import org.jetbrains.kotlin.ir.util.IdSignature
import org.jetbrains.kotlin.ir.util.SymbolTable
import org.jetbrains.kotlin.library.KotlinLibrary
import org.jetbrains.kotlin.name.FqName

@RequiresOptIn("Internal API of the IR linker. Not supposed to be used outside the linker.")
annotation class IrLinkerInternalApi

@OptIn(IrLinkerInternalApi::class)
abstract class KotlinIrLinker(
    val symbolTable: SymbolTable,
    private val friendModules: Map<KotlinLibrary, Collection<KotlinLibrary>>,
    val errorCallback: (String) -> Unit,
    val deserializedSymbolPostProcessor: (IrSymbol, IdSignature, IrFileSymbol) -> IrSymbol = { symbol, _, _ -> symbol },
) : IrProvider {
    constructor(
        configuration: CompilerConfiguration,
        symbolTable: SymbolTable,
        friendModules: Map<KotlinLibrary, Collection<KotlinLibrary>>,
        deserializedSymbolPostProcessor: (IrSymbol, IdSignature, IrFileSymbol) -> IrSymbol = { symbol, _, _ -> symbol },
    ) : this(
        symbolTable,
        friendModules,
        errorCallback = { configuration.report(PartialLinkageDiagnostics.IR_LINKER_ERROR, it) },
        deserializedSymbolPostProcessor
    )

    private val moduleDeserializersByPackageName = mutableMapOf<FqName, MutableList<IrModuleDeserializer>>()
    private val moduleDeserializersWithUnknownPackageNames = mutableListOf<IrModuleDeserializer>()

    private fun resolveModuleDeserializer(idSignature: IdSignature): IrModuleDeserializer? =
        firstModuleDeserializerOrNull(idSignature.packageFqName()) { idSignature in it }

    private inline fun firstModuleDeserializerOrNull(
        packageFqName: FqName,
        filter: (IrModuleDeserializer) -> Boolean,
    ): IrModuleDeserializer? = moduleDeserializersByPackageName[packageFqName]?.firstOrNull(filter)
        ?: moduleDeserializersWithUnknownPackageNames.firstOrNull(filter)
}
