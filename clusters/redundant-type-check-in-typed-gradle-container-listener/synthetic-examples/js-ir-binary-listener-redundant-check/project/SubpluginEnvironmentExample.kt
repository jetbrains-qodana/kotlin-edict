package edict.examples.jsirbinarylistener

import org.gradle.api.DomainObjectSet
import org.gradle.api.Task
import org.gradle.api.tasks.TaskProvider

class SubpluginEnvironment private constructor() {
    fun addSubpluginOptions(
        kotlinCompilation: KotlinCompilation<*>,
        configureKotlinTask: (KotlinCompilationTask<*>) -> Unit,
    ) {
        if (kotlinCompilation is KotlinJsIrCompilation) {
            kotlinCompilation.binaries.all {
                if (it is JsIrBinary) {
                    it.linkTask.configure(configureKotlinTask)
                }
            }
        }
    }
}

typealias KotlinAnyOptionsDeprecated = Any

interface KotlinCompilation<UNUSED : KotlinAnyOptionsDeprecated>

interface HasBinaries<out T : DomainObjectSet<*>> {
    val binaries: T
}

open class KotlinJsCompilation internal constructor(
    override val binaries: KotlinJsBinaryContainer,
) : KotlinCompilation<KotlinAnyOptionsDeprecated>, HasBinaries<KotlinJsBinaryContainer>

open class KotlinJsIrCompilation internal constructor(
    binaries: KotlinJsBinaryContainer,
) : KotlinJsCompilation(binaries)

open class KotlinJsBinaryContainer(
    private val backingContainer: DomainObjectSet<JsIrBinary>,
) : DomainObjectSet<JsIrBinary> by backingContainer

interface JsBinary

sealed class JsIrBinary(val linkTask: TaskProvider<KotlinJsIrLink>) : JsBinary

interface KotlinCommonCompilerOptions

interface KotlinJsCompilerOptions : KotlinCommonCompilerOptions

interface KotlinCompilationTask<out CO : KotlinCommonCompilerOptions> : Task

abstract class Kotlin2JsCompile : KotlinCompilationTask<KotlinJsCompilerOptions>

abstract class KotlinJsIrLink : Kotlin2JsCompile()
