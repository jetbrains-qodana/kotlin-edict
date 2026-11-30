package org.jetbrains.kotlin.backend.common.serialization

import org.jetbrains.kotlin.backend.common.serialization.encodings.BinarySymbolData
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.util.IdSignature
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.backend.common.serialization.proto.IrDeclaration as ProtoDeclaration
import org.jetbrains.kotlin.backend.common.serialization.proto.IrFile as ProtoFile

abstract class IrFileDeserializer {
    abstract val file: IrFile
    abstract val symbolDeserializer: IrSymbolDeserializer
    abstract val declarationDeserializer: IrDeclarationDeserializer
    abstract val reversedSignatureIndex: Map<IdSignature, Int>

    abstract fun deserializeDeclaration(idSig: IdSignature): IrDeclaration?
    abstract fun deserializeFileImplicitDataIfFirstUse(): Boolean
    abstract fun getAllMatchingSignatures(callableId: CallableId, signatureKind: BinarySymbolData.SymbolKind): List<IdSignature>
}

class IrFileDeserializerImpl(
    override val file: IrFile,
    private val libraryFile: IrLibraryFile,
    fileProto: ProtoFile,
    override val symbolDeserializer: IrSymbolDeserializer,
    override val declarationDeserializer: IrDeclarationDeserializer,
) : IrFileDeserializer() {
    override val reversedSignatureIndex = fileProto.declarationIdList.associateBy { symbolDeserializer.deserializeIdSignature(it) }

    override fun deserializeDeclaration(idSig: IdSignature): IrDeclaration? {
        val proto = loadTopLevelDeclarationProto(idSig)
        if (!declarationDeserializer.deserializeTypeAliases && proto.declaratorCase == ProtoDeclaration.DeclaratorCase.IR_TYPE_ALIAS)
            return null
        return declarationDeserializer.deserializeDeclaration(proto, file.startOffset).also {
            file.declarations += it
        }
    }

    private fun loadTopLevelDeclarationProto(idSig: IdSignature): ProtoDeclaration {
        val idSigIndex = reversedSignatureIndex[idSig] ?: error("Not found Idx for $idSig")
        return libraryFile.declaration(idSigIndex)
    }

    override fun deserializeFileImplicitDataIfFirstUse(): Boolean = error("Stub")
    override fun getAllMatchingSignatures(callableId: CallableId, signatureKind: BinarySymbolData.SymbolKind): List<IdSignature> = error("Stub")
}

private val ProtoFile.declarationIdList: List<Int>
    get() = legacyTopLevelDeclarationSignaturesList

abstract class IrLibraryFile {
    abstract fun declaration(index: Int): ProtoDeclaration
}
