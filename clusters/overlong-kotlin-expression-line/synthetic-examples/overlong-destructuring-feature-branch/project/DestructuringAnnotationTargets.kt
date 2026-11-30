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
                        annotated.name == SpecialNames.DESTRUCT -> if (session.languageVersionSettings.supportsFeature(LanguageFeature.LocalVariableTargetedAnnotationOnDestructuring)) {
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
        is FirBackingField -> TargetLists.T_BACKING_FIELD
        else -> TargetLists.EMPTY
    }
}

private typealias TargetLists = AnnotationTargetLists

interface FirAnnotationContainer
abstract class FirCallableDeclaration : FirAnnotationContainer
abstract class FirVariable : FirCallableDeclaration()
abstract class FirBackingField : FirVariable() {
    abstract val propertySymbol: FirPropertySymbol
}
abstract class FirProperty : FirVariable() {
    abstract val symbol: FirPropertySymbol
    abstract val name: Name
    abstract val isCatchParameter: Boolean?
    abstract val isForLoopParameter: Boolean?
}
sealed class FirPropertySymbol {
    abstract val fir: FirProperty
    abstract val hasAnnotatableBackingField: Boolean
    abstract fun getContainingClassSymbol(): FirClassLikeSymbol<*>?
}
abstract class FirLocalPropertySymbol : FirPropertySymbol()
abstract class FirClassLikeSymbol<Declaration> {
    abstract val classKind: ClassKind
}
val FirCallableDeclaration.propertyIfBackingField: FirCallableDeclaration
    get() = (this as? FirBackingField)?.propertySymbol?.fir ?: this

enum class ClassKind { CLASS, ANNOTATION_CLASS }

data class Name private constructor(val value: String) {
    companion object {
        fun special(value: String): Name = Name(value)
    }
}
object SpecialNames {
    @JvmField
    val DESTRUCT = Name.special("<destruct>")
}

class FirSession(val languageSettings: LanguageVersionSettings)
val FirSession.languageVersionSettings: LanguageVersionSettings get() = languageSettings
interface LanguageVersionSettings {
    fun supportsFeature(feature: LanguageFeature): Boolean
}
enum class LanguageFeature { LocalVariableTargetedAnnotationOnDestructuring }

enum class KotlinTarget {
    DESTRUCTURING_DECLARATION, LOCAL_VARIABLE, PROPERTY_SETTER, VALUE_PARAMETER,
    MEMBER_PROPERTY, MEMBER_PROPERTY_WITHOUT_FIELD_OR_DELEGATE, PROPERTY, PROPERTY_GETTER, BACKING_FIELD, FIELD,
}
class AnnotationTargetList(
    val defaultTargets: List<KotlinTarget>,
    val canBeSubstituted: List<KotlinTarget> = emptyList(),
    val onlyWithUseSiteTarget: List<KotlinTarget> = emptyList(),
)

@RequiresOptIn
annotation class AnnotationTargetListForDeprecation

object AnnotationTargetLists {
    val EMPTY = AnnotationTargetList(emptyList())
    val T_DESTRUCTURING_DECLARATION = AnnotationTargetList(listOf(KotlinTarget.DESTRUCTURING_DECLARATION))
    val T_DESTRUCTURING_DECLARATION_NEW = AnnotationTargetList(
        listOf(KotlinTarget.DESTRUCTURING_DECLARATION), listOf(KotlinTarget.LOCAL_VARIABLE),
    )
    val T_LOCAL_VARIABLE = AnnotationTargetList(
        listOf(KotlinTarget.LOCAL_VARIABLE),
        onlyWithUseSiteTarget = listOf(KotlinTarget.PROPERTY_SETTER, KotlinTarget.VALUE_PARAMETER),
    )
    val T_CATCH_PARAMETER = AnnotationTargetList(listOf(KotlinTarget.LOCAL_VARIABLE, KotlinTarget.VALUE_PARAMETER))
    val T_VALUE_PARAMETER_WITHOUT_VAL = AnnotationTargetList(listOf(KotlinTarget.VALUE_PARAMETER))
    val T_BACKING_FIELD = AnnotationTargetList(listOf(KotlinTarget.BACKING_FIELD), listOf(KotlinTarget.FIELD))

    @AnnotationTargetListForDeprecation
    val T_MEMBER_PROPERTY_IN_ANNOTATION = AnnotationTargetList(
        listOf(
            KotlinTarget.MEMBER_PROPERTY_WITHOUT_FIELD_OR_DELEGATE,
            KotlinTarget.MEMBER_PROPERTY,
            KotlinTarget.PROPERTY,
        ),
        onlyWithUseSiteTarget = listOf(
            KotlinTarget.VALUE_PARAMETER,
            KotlinTarget.PROPERTY_GETTER,
            KotlinTarget.PROPERTY_SETTER,
        ),
    )
}
