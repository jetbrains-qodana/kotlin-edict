package edict.examples.npmcompilationlistener

import org.gradle.api.DomainObjectSet
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Project
import java.io.Serializable

class KotlinProjectNpmResolver(
    project: Project,
    var resolver: KotlinRootNpmResolver,
) : Serializable {
    val projectPath by lazy { project.path }
    private val byCompilation = mutableMapOf<String, KotlinCompilationNpmResolver>()
    private var resolution: KotlinProjectNpmResolution? = null

    private fun addTargetListeners(target: KotlinJsIrTarget) {
        check(resolution == null) { resolver.alreadyResolvedMessage("add target $target") }

        if (target.platformType == resolver.platform && target.wasmTargetType != KotlinWasmTargetType.WASI
        ) {
            target.compilations.all { compilation ->
                if (compilation is KotlinJsIrCompilation) {
                    addCompilation(compilation)
                }
            }
        }
    }

    @Synchronized
    private fun addCompilation(compilation: KotlinJsIrCompilation) {
        check(resolution == null) { resolver.alreadyResolvedMessage("add compilation $compilation") }
        byCompilation[compilation.disambiguatedName] = KotlinCompilationNpmResolver(this, compilation)
    }
}

interface KotlinCompilation<UNUSED : Any> {
    val disambiguatedName: String
}

open class KotlinJsCompilation internal constructor(
    override val disambiguatedName: String,
) : KotlinCompilation<Any>

open class KotlinJsIrCompilation internal constructor(
    disambiguatedName: String,
) : KotlinJsCompilation(disambiguatedName)

abstract class KotlinOnlyTarget<T : KotlinCompilation<Any>>(
    val platformType: KotlinPlatformType,
) {
    open lateinit var compilations: NamedDomainObjectContainer<T>
        internal set
}

interface HasBinaries<out T : DomainObjectSet<*>> {
    val binaries: T
}

abstract class KotlinTargetWithBinaries<T : KotlinCompilation<Any>, out R : DomainObjectSet<*>> internal constructor(
    platformType: KotlinPlatformType,
) : KotlinOnlyTarget<T>(platformType), HasBinaries<R>

abstract class KotlinJsIrTarget internal constructor(
    platformType: KotlinPlatformType,
) : KotlinTargetWithBinaries<KotlinJsIrCompilation, KotlinJsBinaryContainer>(platformType) {
    open var wasmTargetType: KotlinWasmTargetType? = null
        internal set
}

open class KotlinJsBinaryContainer(
    private val backingContainer: DomainObjectSet<JsIrBinary>,
) : DomainObjectSet<JsIrBinary> by backingContainer

sealed class JsIrBinary

enum class KotlinPlatformType { common, jvm, js, androidJvm, native, wasm }

enum class KotlinWasmTargetType { WASI, JS }

class KotlinRootNpmResolver(internal val platform: KotlinPlatformType) : Serializable {
    fun alreadyResolvedMessage(action: String) = "Cannot $action. NodeJS projects already resolved."
}

class KotlinProjectNpmResolution

class KotlinCompilationNpmResolver(
    val projectResolver: KotlinProjectNpmResolver,
    val compilation: KotlinJsIrCompilation,
) : Serializable
