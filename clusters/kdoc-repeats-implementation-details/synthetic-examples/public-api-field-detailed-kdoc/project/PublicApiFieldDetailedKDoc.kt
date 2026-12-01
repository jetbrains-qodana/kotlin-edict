internal class SymbolLightFieldForProperty private constructor() {
    /**
     * Whether the field of this property is public API, so `RenameFieldsLowering` never renames it: a field with the public or
     * protected visibility, which only `const`, `@JvmField` and `lateinit` fields can have. An `internal` field is public in the class
     * file, but it isn't public API.
     */
    private val KaPropertySymbol.hasPublicApiField: Boolean
        get() = when (fieldVisibility) {
            KaSymbolVisibility.PUBLIC, KaSymbolVisibility.PROTECTED -> true
            else -> false
        }
}

private val KaPropertySymbol.fieldVisibility: KaSymbolVisibility
    get() = when {
        visibility == KaSymbolVisibility.PRIVATE || !canHaveNonPrivateField -> KaSymbolVisibility.PRIVATE
        else -> (setter ?: this).visibility
    }

internal val KaPropertySymbol.isConstOrJvmField: Boolean get() = isConst || isJvmField
internal val KaPropertySymbol.isJvmField: Boolean get() = backingFieldSymbol?.hasJvmFieldAnnotation() == true
internal val KaPropertySymbol.isConst: Boolean get() = (this as? KaKotlinPropertySymbol)?.isConst == true
internal val KaPropertySymbol.isLateInit: Boolean get() = (this as? KaKotlinPropertySymbol)?.isLateInit == true
internal val KaPropertySymbol.canHaveNonPrivateField: Boolean get() = isConstOrJvmField || isLateInit

internal fun KaAnnotatedSymbol.hasJvmFieldAnnotation(): Boolean = JvmStandardClassIds.Annotations.JvmField in annotations

interface KaLifetimeOwner
interface KaSymbol : KaLifetimeOwner
interface KaAnnotated {
    val annotations: KaAnnotationList
}
interface KaAnnotatedSymbol : KaSymbol, KaAnnotated
interface KaNamedSymbol : KaSymbol
interface KaContextReceiversOwner : KaLifetimeOwner
sealed interface KaDeclarationSymbol : KaSymbol, KaAnnotatedSymbol {
    val visibility: KaSymbolVisibility
}
sealed class KaCallableSymbol : KaDeclarationSymbol, KaContextReceiversOwner
sealed class KaVariableSymbol : KaCallableSymbol(), KaNamedSymbol
sealed class KaPropertySymbol : KaVariableSymbol() {
    abstract val setter: KaPropertySetterSymbol?
    abstract val backingFieldSymbol: KaBackingFieldSymbol?
}
abstract class KaKotlinPropertySymbol : KaPropertySymbol() {
    abstract val isLateInit: Boolean
    abstract val isConst: Boolean
}
abstract class KaBackingFieldSymbol : KaVariableSymbol() {
    final override val visibility: KaSymbolVisibility get() = KaSymbolVisibility.PRIVATE
}
sealed class KaFunctionSymbol : KaCallableSymbol()
sealed class KaPropertyAccessorSymbol : KaFunctionSymbol()
abstract class KaPropertySetterSymbol : KaPropertyAccessorSymbol()

enum class KaSymbolVisibility {
    PUBLIC, PROTECTED, INTERNAL, PACKAGE_PROTECTED, PACKAGE_PRIVATE, PRIVATE, LOCAL, UNKNOWN,
}

interface KaAnnotation : KaLifetimeOwner
interface KaAnnotationList : List<KaAnnotation>, KaLifetimeOwner {
    operator fun contains(classId: ClassId): Boolean
    operator fun get(classId: ClassId): List<KaAnnotation>
    val classIds: Collection<ClassId>
}

data class FqName(private val value: String)
data class ClassId(val packageFqName: FqName, val relativeClassName: FqName, val isLocal: Boolean)

object JvmStandardClassIds {
    val BASE_JVM_PACKAGE = FqName("kotlin.jvm")

    object Annotations {
        val JvmField = "JvmField".jvmId()
    }
}

private fun String.jvmId(): ClassId = ClassId(JvmStandardClassIds.BASE_JVM_PACKAGE, FqName(this), isLocal = false)
