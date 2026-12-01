package examples.accessorprefix

internal class JKlibInlineFunctionSymbolResolver(context: JKlibPreSerializationLoweringContext) {
    private val symbolFinder = context.symbolFinder
    private val signatureComputer = context.signatureComputer

    private fun findFunction(signature: IdSignature): IrSymbol? {
        if (signature is IdSignature.AccessorSignature) {
            val property = findProperty(signature.propertySignature)?.owner ?: return null
            val isGetter = signature.accessorSignature.shortName.startsWith(GETTER_PREFIX)
            return (if (isGetter) property.getter else property.setter)?.symbol
        }
        return null
    }

    private fun findProperty(signature: IdSignature): IrPropertySymbol? {
        val common = signature.asPublic() ?: return null
        val candidates = enclosingClassOf(common)?.members<IrProperty>(common.shortName)
            ?: symbolFinder.findProperties(common.callableId()).map { it.owner }
        return candidates.matching(signature)?.symbol
    }

    private fun enclosingClassOf(common: IdSignature.CommonSignature): IrClassSymbol? {
        val classSegments = common.nameSegments.dropLast(1)
        if (classSegments.isEmpty()) return null
        return symbolFinder.findClass(ClassId(FqName(common.packageFqName), FqName.fromSegments(classSegments), isLocal = false))
    }

    private inline fun <reified T : IrDeclarationWithName> IrClassSymbol.members(name: String): List<T> =
        owner.declarations.filterIsInstance<T>().filter { it.name.asString() == name }

    private fun <T : IrDeclaration> List<T>.matching(signature: IdSignature): T? =
        firstOrNull { signatureComputer.computeSignature(it) == signature }

    private fun IdSignature.CommonSignature.callableId() =
        CallableId(FqName(packageFqName), Name.guessByFirstCharacter(shortName))

    private companion object {
        const val GETTER_PREFIX = "<get-"
    }
}

internal sealed class IdSignature {
    open fun asPublic(): CommonSignature? = null

    class CommonSignature(val packageFqName: String, val declarationFqName: String, val id: Long?, val mask: Long) : IdSignature() {
        val shortName: String = declarationFqName.substringAfterLast('.')
        val nameSegments: List<String> = declarationFqName.split('.')
        override fun asPublic(): CommonSignature = this
        override fun equals(other: Any?): Boolean =
            other is CommonSignature && packageFqName == other.packageFqName && declarationFqName == other.declarationFqName &&
                id == other.id && mask == other.mask
        override fun hashCode(): Int = listOf(packageFqName, declarationFqName, id, mask).hashCode()
    }

    class AccessorSignature(val propertySignature: IdSignature, val accessorSignature: CommonSignature) : IdSignature() {
        override fun asPublic(): CommonSignature = accessorSignature
        override fun equals(other: Any?): Boolean = other is AccessorSignature && accessorSignature == other.accessorSignature
        override fun hashCode(): Int = accessorSignature.hashCode()
    }
}

internal interface IrSymbol
internal interface IrPropertySymbol : IrSymbol { val owner: IrProperty }
internal interface IrClassSymbol : IrSymbol { val owner: IrClass }
internal interface IrSimpleFunctionSymbol : IrSymbol
internal interface IrDeclaration { val symbol: IrSymbol }
internal interface IrDeclarationWithName : IrDeclaration { var name: Name }
internal abstract class IrProperty : IrDeclarationWithName {
    abstract override val symbol: IrPropertySymbol
    abstract var getter: IrSimpleFunction?
    abstract var setter: IrSimpleFunction?
}
internal abstract class IrSimpleFunction : IrDeclarationWithName { abstract override val symbol: IrSimpleFunctionSymbol }
internal abstract class IrClass { abstract val declarations: List<IrDeclaration> }

internal data class FqName(val value: String) {
    companion object { fun fromSegments(segments: List<String>) = FqName(segments.joinToString(".")) }
}
internal data class Name(private val value: String) {
    fun asString(): String = value
    companion object { fun guessByFirstCharacter(name: String) = Name(name) }
}
internal data class ClassId(val packageFqName: FqName, val relativeClassName: FqName, val isLocal: Boolean)
internal data class CallableId(val packageName: FqName, val callableName: Name)
internal abstract class SymbolFinder {
    abstract fun findClass(classId: ClassId): IrClassSymbol?
    abstract fun findProperties(callableId: CallableId): Iterable<IrPropertySymbol>
}
internal abstract class PublicIdSignatureComputer { abstract fun computeSignature(declaration: IrDeclaration): IdSignature }
internal class JKlibPreSerializationLoweringContext(val symbolFinder: SymbolFinder, val signatureComputer: PublicIdSignatureComputer)
