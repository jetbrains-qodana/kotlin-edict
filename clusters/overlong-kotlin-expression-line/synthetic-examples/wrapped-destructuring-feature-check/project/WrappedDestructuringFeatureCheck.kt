package edict.examples.annotationtargets

import org.jetbrains.kotlin.config.LanguageFeature
import org.jetbrains.kotlin.config.LanguageFeature.LocalVariableTargetedAnnotationOnDestructuring

fun getActualTargetList(container: FirAnnotationContainer, session: FirSession): AnnotationTargetList {
    val annotated =
        if (container is FirBackingField) {
            when {
                !container.propertySymbol.hasAnnotatableBackingField -> container.propertyIfBackingField
                container.propertySymbol.getContainingClassSymbol()?.classKind == ClassKind.ANNOTATION_CLASS -> {
                    @OptIn(AnnotationTargetListForDeprecation::class)
                    return TargetLists.T_MEMBER_PROPERTY_IN_ANNOTATION
                }
                else -> container
            }
        } else container

    return when (annotated) {
        is FirProperty -> {
            when {
                annotated.symbol is FirLocalPropertySymbol ->
                    when {
                        annotated.name == SpecialNames.DESTRUCT -> if (session.languageVersionSettings.supportsFeature(
                                LocalVariableTargetedAnnotationOnDestructuring
                            )) {
                            TargetLists.T_DESTRUCTURING_DECLARATION_NEW
                        } else {
                            TargetLists.T_DESTRUCTURING_DECLARATION
                        }
                        annotated.isCatchParameter == true -> TargetLists.T_CATCH_PARAMETER
                        annotated.isForLoopParameter == true -> TargetLists.T_VALUE_PARAMETER_WITHOUT_VAL
                        else -> TargetLists.T_LOCAL_VARIABLE
                    }
                else -> TargetLists.EMPTY
            }
        }
        else -> TargetLists.EMPTY
    }
}

interface FirAnnotationContainer
abstract class FirCallableDeclaration : FirAnnotationContainer
abstract class FirVariable : FirCallableDeclaration()
abstract class FirProperty : FirVariable() {
    abstract val name: Name
    abstract val symbol: FirPropertySymbol
    abstract val isCatchParameter: Boolean?
    abstract val isForLoopParameter: Boolean?
}
abstract class FirBackingField : FirVariable() {
    abstract val propertySymbol: FirPropertySymbol
}
private val FirCallableDeclaration.propertyIfBackingField: FirCallableDeclaration
    get() = if (this is FirBackingField) propertySymbol.fir else this

sealed class FirPropertySymbol {
    lateinit var fir: FirProperty
    open val hasBackingFieldTarget: Boolean = false
    open val containingClassSymbol: FirClassLikeSymbol<*>? = null
}
class FirLocalPropertySymbol : FirPropertySymbol()
private val FirPropertySymbol.hasAnnotatableBackingField: Boolean get() = hasBackingFieldTarget
private fun FirPropertySymbol.getContainingClassSymbol(): FirClassLikeSymbol<*>? = containingClassSymbol
abstract class FirClassLikeSymbol<Declaration> {
    abstract val classKind: ClassKind
}
enum class ClassKind { ANNOTATION_CLASS, CLASS }

data class Name private constructor(val value: String) {
    companion object {
        fun special(value: String): Name = Name(value)
    }
}
object SpecialNames {
    @JvmField
    val DESTRUCT = Name.special("<destruct>")
}

abstract class FirSession {
    abstract val languageSettingsComponent: FirLanguageSettingsComponent
}
class FirLanguageSettingsComponent(val languageVersionSettings: LanguageVersionSettings)
private val FirSession.languageVersionSettings: LanguageVersionSettings
    get() = languageSettingsComponent.languageVersionSettings
interface LanguageVersionSettings {
    fun getFeatureSupport(feature: LanguageFeature): LanguageFeature.State
    fun supportsFeature(feature: LanguageFeature): Boolean =
        getFeatureSupport(feature) == LanguageFeature.State.ENABLED
}

enum class KotlinTarget { DESTRUCTURING_DECLARATION, LOCAL_VARIABLE, VALUE_PARAMETER, MEMBER_PROPERTY, PROPERTY }
class AnnotationTargetList(val defaultTargets: List<KotlinTarget>, val extraTargets: List<KotlinTarget> = emptyList())

@RequiresOptIn
annotation class AnnotationTargetListForDeprecation

object AnnotationTargetLists {
    val EMPTY = AnnotationTargetList(emptyList())
    val T_DESTRUCTURING_DECLARATION = AnnotationTargetList(listOf(KotlinTarget.DESTRUCTURING_DECLARATION))
    val T_DESTRUCTURING_DECLARATION_NEW = AnnotationTargetList(
        listOf(KotlinTarget.DESTRUCTURING_DECLARATION),
        listOf(KotlinTarget.LOCAL_VARIABLE),
    )
    val T_CATCH_PARAMETER = AnnotationTargetList(listOf(KotlinTarget.LOCAL_VARIABLE, KotlinTarget.VALUE_PARAMETER))
    val T_VALUE_PARAMETER_WITHOUT_VAL = AnnotationTargetList(listOf(KotlinTarget.VALUE_PARAMETER))
    val T_LOCAL_VARIABLE = AnnotationTargetList(listOf(KotlinTarget.LOCAL_VARIABLE))

    @AnnotationTargetListForDeprecation
    val T_MEMBER_PROPERTY_IN_ANNOTATION = AnnotationTargetList(
        listOf(KotlinTarget.MEMBER_PROPERTY, KotlinTarget.PROPERTY),
    )
}
private typealias TargetLists = AnnotationTargetLists
