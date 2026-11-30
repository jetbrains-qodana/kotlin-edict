package org.jetbrains.kotlin.backend.common.serialization

import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.util.IdSignature
import org.jetbrains.kotlin.backend.common.serialization.proto.IrAnnotation as ProtoAnnotation
import org.jetbrains.kotlin.backend.common.serialization.proto.IrDeclaration as ProtoDeclaration
import org.jetbrains.kotlin.backend.common.serialization.proto.IrFile as ProtoFile

class IrFileDeserializer(
    val file: IrFile,
    private val libraryFile: IrLibraryFile,
    fileProto: ProtoFile,
    val symbolDeserializer: IrSymbolDeserializer,
    private val declarationDeserializer: IrDeclarationDeserializer,
) {
    val reversedSignatureIndex: Map<IdSignature, Int> = fileProto.declarationIdList.associateBy { topLevelDeclarationIndex ->
        symbolDeserializer.deserializeIdSignature(topLevelDeclarationIndex)
    }

    private var protoAnnotationsPendingDeserialization: List<ProtoAnnotation>? = fileProto.annotationList

    internal fun deserializeDeclaration(idSig: IdSignature): IrDeclaration? {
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

    fun deserializeFileImplicitDataIfFirstUse(): Boolean {
        protoAnnotationsPendingDeserialization?.let {
            file.annotations += declarationDeserializer.deserializeAnnotations(it, file.startOffset)
            protoAnnotationsPendingDeserialization = null
            return true
        }
        return false
    }

    internal fun collectAllMatchingSignatures(
        topLevelCallableId: TopLevelCallableIdAndKind,
        output: MutableCollection<IdSignature>,
    ): Unit = error("Stub")
}

private val ProtoFile.declarationIdList: List<Int>
    get() = legacyTopLevelDeclarationSignaturesList

abstract class IrLibraryFile {
    abstract fun declaration(index: Int): ProtoDeclaration
}
