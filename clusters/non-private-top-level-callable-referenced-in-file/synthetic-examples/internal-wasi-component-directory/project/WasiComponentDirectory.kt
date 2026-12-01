package example.wasmcomponent

@ExperimentalWasmDsl
internal class ExecutableWasmWasi(
    compilation: KotlinJsIrCompilation,
    name: String,
    mode: KotlinJsBinaryMode,
) : ExecutableWasm(
    compilation,
    name,
    mode
) {
    val componentTask: TaskProvider<WasmComponentizeTask> =
        WasmComponentizeTask.register(compilation, componentTaskName()) {
            inputFile.set(wasmFileFromJsFileByMode())
            outputDirectory.set(outputDirBase.map { it.dir(COMPONENT_DIRECTORY_NAME) })
        }

    override val mainWasmFile: Provider<RegularFile> = componentTask.flatMap {
        wasmFileFromJsFile(it.outputDirectory.file(mainFileName))
    }

    private fun componentTaskName(): String =
        "${linkTaskName}Componentize"
}

internal const val COMPONENT_DIRECTORY_NAME = "component"

@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY)
annotation class ExperimentalWasmDsl

open class KotlinJsCompilation
open class KotlinJsIrCompilation internal constructor() : KotlinJsCompilation()

enum class KotlinJsBinaryMode {
    PRODUCTION,
    DEVELOPMENT,
}

interface JsBinary {
    val compilation: KotlinJsCompilation
    val name: String
    val mode: KotlinJsBinaryMode
}

sealed class JsIrBinary(
    final override val compilation: KotlinJsIrCompilation,
    final override val name: String,
    override val mode: KotlinJsBinaryMode,
) : JsBinary {
    val linkTaskName: String get() = error("Stub")
    val outputDirBase: Provider<Directory> get() = error("Stub")
    val mainFileName: Provider<String> get() = error("Stub")
    val mainFile: Provider<RegularFile> get() = error("Stub")

    protected fun wasmFileFromJsFile(jsFile: Provider<RegularFile>): Provider<RegularFile> = error("Stub")
}

open class Executable(
    compilation: KotlinJsIrCompilation,
    name: String,
    mode: KotlinJsBinaryMode,
) : JsIrBinary(compilation, name, mode)

interface WasmBinary {
    val outputDirBase: Provider<Directory>
    val mainOptimizedFile: Provider<RegularFile>
    val mainWasmFile: Provider<RegularFile>
}

open class ExecutableWasm(
    compilation: KotlinJsIrCompilation,
    name: String,
    mode: KotlinJsBinaryMode,
) : Executable(compilation, name, mode), WasmBinary {
    override val mainOptimizedFile: Provider<RegularFile> get() = error("Stub")
    override val mainWasmFile: Provider<RegularFile> = wasmFileFromJsFileByMode()

    internal fun wasmFileFromJsFileByMode(): Provider<RegularFile> = if (mode == KotlinJsBinaryMode.PRODUCTION) {
        wasmFileFromJsFile(mainOptimizedFile)
    } else {
        wasmFileFromJsFile(mainFile)
    }
}

@ExperimentalWasmDsl
abstract class WasmComponentizeTask internal constructor() : DefaultTask() {
    abstract val inputFile: RegularFileProperty
    abstract val outputDirectory: DirectoryProperty

    internal companion object {
        internal fun register(
            compilation: KotlinJsIrCompilation,
            name: String,
            configuration: WasmComponentizeTask.() -> Unit = {},
        ): TaskProvider<WasmComponentizeTask> = error("Stub")
    }
}

interface Task
abstract class DefaultTask : Task
interface TaskProvider<T : Task> : Provider<T>

fun interface Transformer<OUT, IN> {
    fun transform(input: IN): OUT
}

interface Provider<T> {
    fun <S> map(transformer: Transformer<out S, in T>): Provider<S>
    fun <S> flatMap(transformer: Transformer<out Provider<out S>, in T>): Provider<S>
}

interface Property<T> : Provider<T> {
    fun set(value: T?)
    fun set(provider: Provider<out T>)
}

interface FileSystemLocation
interface FileSystemLocationProperty<T : FileSystemLocation> : Property<T>

interface Directory : FileSystemLocation {
    fun dir(path: String): Directory
}

interface RegularFile : FileSystemLocation
interface RegularFileProperty : FileSystemLocationProperty<RegularFile>

interface DirectoryProperty : FileSystemLocationProperty<Directory> {
    fun file(path: Provider<out CharSequence>): Provider<RegularFile>
}
