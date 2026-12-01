package org.jetbrains.kotlin.light.classes.symbol.fields

@RequiresOptIn
annotation class KaImplementationDetail

class ClassId

object JvmStandardClassIds {
    object Annotations {
        val JvmField = ClassId()
    }
}

interface KaAnnotationList {
    operator fun contains(classId: ClassId): Boolean
}

interface KaAnnotatedSymbol {
    val annotations: KaAnnotationList
}

interface KaDeclarationSymbol : KaAnnotatedSymbol {
    val visibility: KaSymbolVisibility
}

enum class KaSymbolVisibility {
    PUBLIC, PROTECTED, INTERNAL, PACKAGE_PROTECTED, PACKAGE_PRIVATE, PRIVATE, LOCAL, UNKNOWN,
}

sealed class KaCallableSymbol : KaDeclarationSymbol
sealed class KaVariableSymbol : KaCallableSymbol()
sealed class KaFunctionSymbol : KaCallableSymbol()
sealed class KaPropertyAccessorSymbol : KaFunctionSymbol()

@SubclassOptInRequired(KaImplementationDetail::class)
abstract class KaPropertySetterSymbol : KaPropertyAccessorSymbol()

@SubclassOptInRequired(KaImplementationDetail::class)
abstract class KaBackingFieldSymbol : KaVariableSymbol()

sealed class KaPropertySymbol : KaVariableSymbol() {
    abstract val setter: KaPropertySetterSymbol?
    abstract val backingFieldSymbol: KaBackingFieldSymbol?
}

@SubclassOptInRequired(KaImplementationDetail::class)
abstract class KaKotlinPropertySymbol : KaPropertySymbol() {
    abstract val isLateInit: Boolean
    abstract val isConst: Boolean
}

internal fun KaAnnotatedSymbol.hasJvmFieldAnnotation(): Boolean = JvmStandardClassIds.Annotations.JvmField in annotations
internal val KaPropertySymbol.isConstOrJvmField: Boolean get() = isConst || isJvmField
internal val KaPropertySymbol.isJvmField: Boolean get() = backingFieldSymbol?.hasJvmFieldAnnotation() == true
internal val KaPropertySymbol.isConst: Boolean get() = (this as? KaKotlinPropertySymbol)?.isConst == true
internal val KaPropertySymbol.isLateInit: Boolean get() = (this as? KaKotlinPropertySymbol)?.isLateInit == true
internal val KaPropertySymbol.canHaveNonPrivateField: Boolean get() = isConstOrJvmField || isLateInit

private val KaPropertySymbol.fieldVisibility: KaSymbolVisibility
    get() = when {
        visibility == KaSymbolVisibility.PRIVATE || !canHaveNonPrivateField -> KaSymbolVisibility.PRIVATE
        else -> (setter ?: this).visibility
    }

/**
 * Whether the field of this property is public API, i.e., public or protected, so the JVM backend keeps its name on a clash.
 */
private val KaPropertySymbol.hasPublicApiField: Boolean
    get() = when (fieldVisibility) {
        KaSymbolVisibility.PUBLIC, KaSymbolVisibility.PROTECTED -> true
        else -> false
    }
