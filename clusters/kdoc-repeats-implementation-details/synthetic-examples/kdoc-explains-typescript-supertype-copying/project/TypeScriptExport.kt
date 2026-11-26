enum class Modality { SEALED, OPEN }
class TypeRef(val owner: IrClass?)
class IrType(val type: TypeRef)
class ExportContext

class IrClass(
    val isInterface: Boolean,
    val isExternal: Boolean = false,
    val modality: Modality = Modality.OPEN,
    val superTypes: List<IrType> = emptyList(),
    private val explicitlyExportable: Boolean? = true,
    private val exported: Boolean = true,
    private val abstractMembersNotExported: Boolean = false,
    private val noRuntime: Boolean = false,
) {
    fun couldBeConvertedToExplicitExport(): Boolean? = explicitlyExportable
    fun isExported(context: ExportContext): Boolean = exported
    fun hasNotExportedAbstractMembers(): Boolean = abstractMembersNotExported
    fun isJsNoRuntime(): Boolean = noRuntime
}

sealed interface InterfaceSuperType {
    data class ImplementableInterface(override val irClass: IrClass) : InterfaceSuperType
    data class NotImplementableInterface(override val irClass: IrClass) : InterfaceSuperType
    val irClass: IrClass
}

class ExportModelGenerator(
    private val allowImplementingInterfaces: Boolean,
    private val context: ExportContext,
) {
    /**
     * With this method we're collecting all the super types that may contain either implementable or non-implementable properties
     * - For interfaces we're looking only parents that contain not-implementable properties
     * - For classes we're looking for both kinds of super-types
     *
     * We're collecting such information to copy those properties into the current declaration to generate a valid TypeScript definition
     *
     * As an example:
     * ```kotlin
     * @JsExport interface Foo
     * @JsExport interface Bar
     *
     * class NotExportedParent : Foo, Bar
     *
     * @JsExport
     * class ExportedChild : NotExportedParent
     * ```
     *
     * For such a class we should do the following:
     * 1. Implementable interfaces and no strict implicit export
     * ```typescript
     * declare interface Foo { readonly [Foo.Symbol]: true }
     * declare namespace Foo { const Symbol: unique symbol; }
     * declare interface Bar { readonly [Bar.Symbol]: true }
     * declare namespace Bar { const Symbol: unique symbol; }
     * declare class ExportedChild implements Foo, Bar {
     *   readonly [Foo.Symbol]: true;
     *   readonly [Bar.Symbol]: true;
     * }
     * ```
     * 2. Implementable interfaces and strict implicit export
     * ```typescript
     * declare interface NotExportedParent extends Foo, Bar {
     *    readonly __doNotUseOrImplementIt: { readonly "NotExportedParent": unique symbol; };
     * }
     * declare class ExportedChild implements NotExportedParent {
     *   readonly [Foo.Symbol]: true;
     *   readonly [Bar.Symbol]: true;
     *   readonly __doNotUseOrImplementIt: { readonly "NotExportedParent": unique symbol; };
     * }
     * ```
     * 3. Not-implementable interfaces and no strict implicit export
     * ```typescript
     * declare interface Foo {
     *    readonly __doNotUseOrImplementIt: { readonly "Foo": unique symbol; };
     * }
     * declare interface Bar {
     *    readonly __doNotUseOrImplementIt: { readonly "Bar": unique symbol; };
     * }
     * declare class ExportedChild implements Foo, Bar {
     *   readonly __doNotUseOrImplementIt: Foo["__doNotUseOrImplementIt"] & Bar["__doNotUseOrImplementIt"]
     * }
     * ```
     * 4. Not-implementable interfaces and strict implicit export
     * ```typescript
     * declare interface NotExportedParent extends Foo, Bar {
     *    readonly __doNotUseOrImplementIt: Foo["__doNotUseOrImplementIt"] & Bar["__doNotUseOrImplementIt"] & {
     *      readonly "NotExportedParent": unique symbol;
     *    };
     * }
     * declare class ExportedChild implements NotExportedParent {
     *   readonly __doNotUseOrImplementIt: NotExportedParent["__doNotUseOrImplementIt"]
     * }
     * ```
     *
     * Because of such complications, strict implicit export should be removed in future because it is unstable and unsupported.
     */
    private fun IrClass.collectAllImplementableAndNotImplementableInterfaces(
        superTypes: Iterable<IrType>,
    ): Collection<InterfaceSuperType> {
        fun MutableCollection<IrClass>.enqueueSuperTypes(superTypes: Iterable<IrType>) =
            superTypes.mapNotNullTo(this) { superType -> superType.type.owner?.takeIf { !it.isExternal } }

        val shouldCopySymbolsOfTransitiveParents = allowImplementingInterfaces && !isInterface
        val result = linkedMapOf<IrClass, InterfaceSuperType>()
        val stack = mutableListOf<IrClass>().apply { enqueueSuperTypes(superTypes) }

        while (stack.isNotEmpty()) {
            val processedClass = stack.removeLast().takeIf { it !in result } ?: continue
            if (processedClass.couldBeConvertedToExplicitExport() == false) {
                result[processedClass] = InterfaceSuperType.NotImplementableInterface(processedClass)
                continue
            }
            if (!processedClass.isExported(context) || processedClass.isExternal) continue
            if (processedClass.hasNotExportedAbstractMembers()) {
                result[processedClass] = InterfaceSuperType.NotImplementableInterface(processedClass)
                continue
            }
            val isSealed = processedClass.modality == Modality.SEALED
            if (processedClass.isInterface && (!processedClass.isJsNoRuntime() || isSealed)) {
                if (allowImplementingInterfaces) {
                    if (!shouldCopySymbolsOfTransitiveParents) continue
                    result[processedClass] = if (isSealed) {
                        InterfaceSuperType.NotImplementableInterface(processedClass)
                    } else {
                        InterfaceSuperType.ImplementableInterface(processedClass)
                    }
                } else {
                    result[processedClass] = InterfaceSuperType.NotImplementableInterface(processedClass)
                    continue
                }
            }
            if (result.isNotEmpty()) stack.enqueueSuperTypes(processedClass.superTypes)
        }
        return result.values
    }
}
