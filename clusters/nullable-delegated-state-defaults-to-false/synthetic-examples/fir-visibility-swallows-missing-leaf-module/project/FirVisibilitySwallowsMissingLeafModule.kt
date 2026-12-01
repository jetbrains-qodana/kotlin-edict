package edict.examples.firvisibility

import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KProperty

class KotlinBuiltIns

abstract class FirSession(val kind: Kind) {
    abstract val nullableModuleData: FirModuleData?

    enum class Kind { Source, Library }
}

val FirSession.moduleData: FirModuleData
    get() = nullableModuleData ?: error("Module data is not registered in $this")

abstract class FirModuleData {
    abstract val session: FirSession
    abstract val friendDependencies: List<FirModuleData>
    abstract val allDependsOnDependencies: List<FirModuleData>
}

fun FirModuleData.canSeeInternalsOf(otherModule: FirModuleData): Boolean {
    return this == otherModule ||
            otherModule in friendDependencies ||
            otherModule in allDependsOnDependencies ||
            this in otherModule.allDependsOnDependencies ||
            allDependsOnDependencies.any { otherModule in it.friendDependencies }
}

interface ModuleDescriptor {
    val builtIns: KotlinBuiltIns
    fun shouldSeeInternalsOf(targetModule: ModuleDescriptor): Boolean
}

class FirModuleDescriptor private constructor(
    val session: FirSession,
    val moduleData: FirModuleData,
    override val builtIns: KotlinBuiltIns,
) : ModuleDescriptor {
    companion object {
        fun createSourceModuleDescriptor(session: FirSession, builtIns: KotlinBuiltIns): FirModuleDescriptor {
            require(session.kind == FirSession.Kind.Source)
            return FirModuleDescriptor(session, session.moduleData, builtIns)
        }

        fun createDependencyModuleDescriptor(moduleData: FirModuleData, builtIns: KotlinBuiltIns): FirModuleDescriptor {
            return FirModuleDescriptor(moduleData.session, moduleData, builtIns)
        }
    }

    override fun shouldSeeInternalsOf(targetModule: ModuleDescriptor): Boolean {
        if (targetModule !is FirModuleDescriptor) return false
        return moduleData.canSeeInternalsOf(targetModule.moduleData)
    }
}

interface IrElement
abstract class IrElementBase : IrElement

abstract class IrModuleFragment : IrElementBase(), IrElement {
    abstract val descriptor: ModuleDescriptor
}

class IrModuleFragmentImpl(override val descriptor: ModuleDescriptor) : IrModuleFragment()

class IrAttributeDelegate<Element : IrElement, Value : Any>(val copyByDefault: Boolean) {
    private val values = IdentityHashMap<Element, Value>()

    operator fun getValue(thisRef: Element, property: KProperty<*>): Value? = values[thisRef]

    operator fun setValue(thisRef: Element, property: KProperty<*>, value: Value?) {
        if (value == null) values.remove(thisRef) else values[thisRef] = value
    }
}

fun <Element : IrElement, Value : Any> irAttribute(copyByDefault: Boolean): IrAttributeDelegate<Element, Value> =
    IrAttributeDelegate(copyByDefault)

internal var IrModuleFragment.leafModule: IrModuleFragment? by irAttribute(copyByDefault = false)
var IrModuleFragment.moduleVisibilityProvider: ModuleVisibilityProvider? by irAttribute(copyByDefault = false)

interface ModuleVisibilityProvider {
    fun canSeeInternals(thisModule: IrModuleFragment, otherModule: IrModuleFragment): Boolean
}

interface Fir2IrComponents {
    val session: FirSession
}

class Fir2IrComponentsStorage(
    override val session: FirSession,
    kotlinBuiltIns: KotlinBuiltIns,
) : Fir2IrComponents {
    val module: IrModuleFragment = IrModuleFragmentImpl(
        FirModuleDescriptor.createSourceModuleDescriptor(session, kotlinBuiltIns)
    ).also {
        it.leafModule = it
        it.moduleVisibilityProvider = Fir2IrModuleVisibilityProvider
    }

    val declarationStorage: Fir2IrDeclarationStorage = Fir2IrDeclarationStorage(this, module)
}

class Fir2IrDeclarationStorage(
    components: Fir2IrComponents,
    private val sourceModule: IrModuleFragment,
) : Fir2IrComponents by components {
    private val irModuleCache: ConcurrentHashMap<FirModuleData, IrModuleFragment> = ConcurrentHashMap()

    fun getDependenciesIrModule(moduleData: FirModuleData): IrModuleFragment {
        return irModuleCache.getOrPut(moduleData) {
            val moduleDescriptor = FirModuleDescriptor.createDependencyModuleDescriptor(moduleData, sourceModule.descriptor.builtIns)
            IrModuleFragmentImpl(moduleDescriptor).also {
                it.leafModule = sourceModule
                it.moduleVisibilityProvider = Fir2IrModuleVisibilityProvider
            }
        }
    }
}

internal object Fir2IrModuleVisibilityProvider : ModuleVisibilityProvider {
    override fun canSeeInternals(thisModule: IrModuleFragment, otherModule: IrModuleFragment): Boolean {
        if (otherModule.moduleVisibilityProvider !is Fir2IrModuleVisibilityProvider) return false

        val thisModuleDesc = thisModule.descriptor as FirModuleDescriptor
        val otherModuleDesc = otherModule.descriptor as FirModuleDescriptor
        if (thisModuleDesc.shouldSeeInternalsOf(otherModuleDesc)) return true

        val leafModuleDescriptor = (otherModule.leafModule?.descriptor as FirModuleDescriptor?) ?: return false
        if (thisModuleDesc.session.kind == FirSession.Kind.Source && thisModuleDesc != leafModuleDescriptor) {
            return leafModuleDescriptor.shouldSeeInternalsOf(otherModuleDesc)
        }

        if (otherModuleDesc.session.kind == FirSession.Kind.Source && otherModuleDesc != leafModuleDescriptor) {
            return thisModuleDesc.shouldSeeInternalsOf(leafModuleDescriptor)
        }
        return false
    }
}
