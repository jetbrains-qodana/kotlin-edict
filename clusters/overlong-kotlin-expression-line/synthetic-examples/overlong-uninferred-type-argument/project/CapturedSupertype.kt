context(context: TypeSystemInferenceExtensionContext)
private inline fun prepareSupertypeForCaptured(
    typeVariable: TypeVariableTypeConstructorMarker,
    typesForRecursiveTypeParameters: List<KotlinTypeMarker>,
    crossinline mapTypeVariable: (TypeArgumentMarker) -> TypeArgumentMarker,
): KotlinTypeMarker = context.intersectTypes(
    typesForRecursiveTypeParameters.map { type ->
        type.replaceArgumentsDeeply {
            when (val typeConstructor = it.getType()?.typeConstructor()) {
                typeVariable -> mapTypeVariable(it)
                is TypeVariableTypeConstructorMarker -> context.createTypeArgument(context.createUninferredType(typeConstructor), it.getVariance())
                else -> it
            }
        }
    }
)

interface KotlinTypeMarker
interface RigidTypeMarker : KotlinTypeMarker
interface SimpleTypeMarker : RigidTypeMarker
interface TypeArgumentMarker
interface TypeConstructorMarker
interface TypeVariableTypeConstructorMarker : TypeConstructorMarker

enum class TypeVariance { IN, OUT, INV }

interface TypeSystemContext {
    fun TypeArgumentMarker.getType(): KotlinTypeMarker?
    fun TypeArgumentMarker.getVariance(): TypeVariance
    fun KotlinTypeMarker.typeConstructor(): TypeConstructorMarker
    fun intersectTypes(types: Collection<KotlinTypeMarker>): KotlinTypeMarker
    fun intersectTypes(types: Collection<SimpleTypeMarker>): SimpleTypeMarker
}

interface TypeSystemBuiltInsContext
interface TypeCheckerProviderContext

interface TypeSystemTypeFactoryContext : TypeSystemContext, TypeSystemBuiltInsContext {
    fun createTypeArgument(type: KotlinTypeMarker, variance: TypeVariance): TypeArgumentMarker
    fun createUninferredType(constructor: TypeConstructorMarker): KotlinTypeMarker
}

interface TypeSystemCommonSuperTypesContext :
    TypeSystemContext, TypeSystemTypeFactoryContext, TypeCheckerProviderContext

interface TypeSystemInferenceExtensionContext :
    TypeSystemContext, TypeSystemBuiltInsContext, TypeSystemCommonSuperTypesContext {
    fun KotlinTypeMarker.replaceArgumentsDeeply(
        replacement: (TypeArgumentMarker) -> TypeArgumentMarker,
    ): KotlinTypeMarker
    fun RigidTypeMarker.replaceArgumentsDeeply(
        replacement: (TypeArgumentMarker) -> TypeArgumentMarker,
    ): RigidTypeMarker
}

context(typeSystem: TypeSystemContext)
fun TypeArgumentMarker.getVariance(): TypeVariance = with(typeSystem) { getVariance() }

context(typeSystem: TypeSystemContext)
fun TypeArgumentMarker.getType(): KotlinTypeMarker? = with(typeSystem) { getType() }

context(typeSystem: TypeSystemContext)
fun KotlinTypeMarker.typeConstructor(): TypeConstructorMarker = with(typeSystem) { typeConstructor() }

context(typeSystem: TypeSystemInferenceExtensionContext)
fun RigidTypeMarker.replaceArgumentsDeeply(replacement: (TypeArgumentMarker) -> TypeArgumentMarker): RigidTypeMarker =
    with(typeSystem) { replaceArgumentsDeeply(replacement) }

context(typeSystem: TypeSystemInferenceExtensionContext)
fun KotlinTypeMarker.replaceArgumentsDeeply(replacement: (TypeArgumentMarker) -> TypeArgumentMarker): KotlinTypeMarker =
    with(typeSystem) { replaceArgumentsDeeply(replacement) }
