@file:Suppress("TYPEALIAS_EXPANSION_DEPRECATION")

package org.jetbrains.kotlin.gradle.targets.web.npm.shared

import com.google.gson.Gson
import org.gradle.api.Action
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.logging.Logger
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.targets.js.npm.*
import java.io.File
import java.io.Serializable
import java.util.zip.ZipFile

/**
 * Writes one `package.json` per compilation of a JS or WasmJS target into [outputDirectory]. Cacheable because every
 * input is a value or a file: no project model, no build service.
 */
@CacheableTask
internal abstract class KotlinSharedPackageJsonTask : DefaultTask() {
    @get:Nested
    abstract val compilationsDependencies: ListProperty<CompilationNpmDependencies>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val outputDirectory = outputDirectory.get().asFile
        compilationsDependencies.get().forEach { compilation ->
            val moduleName = compilation.moduleName.get()
            val direct = compilation.directDependencies.get()
            val others = compilation.toolDependencies.get() + compilation.transitiveArtifacts.files.flatMap { it.npmDependencies() }
            packageJson(
                name = moduleName,
                version = compilation.packageVersion.get(),
                main = compilation.main.get(),
                types = compilation.types.orNull,
                npmDependencies = disambiguateDependencies(moduleName, direct, others, logger).map { it.toDeclaration() },
                packageJsonHandlers = compilation.packageJsonHandlers.get(),
            ).saveTo(outputDirectory.resolve(moduleName).resolve(NpmProject.PACKAGE_JSON))
        }
    }

    private fun File.npmDependencies(): Collection<KotlinNpmDependency> {
        val packageJson = when {
            name == NpmProject.PACKAGE_JSON -> fromSrcPackageJson(this)
            isCompatibleArchive -> ZipFile(this).use { zip ->
                zip.getEntry(NpmProject.PACKAGE_JSON)
                    ?.let { zip.getInputStream(it).reader().use { reader -> Gson().fromJson(reader, PackageJson::class.java) } }
            }
            else -> null
        } ?: return emptyList()
        return packageJson.npmDependencies()
    }
}

internal abstract class CompilationNpmDependencies {
    @get:Input
    abstract val moduleName: Property<String>
    @get:Input
    abstract val packageVersion: Property<String>
    @get:Input
    abstract val main: Property<String>
    @get:Input
    @get:Optional
    abstract val types: Property<String>
    @get:Input
    abstract val directDependencies: SetProperty<DefaultKotlinNpmDependency>
    @get:Input
    abstract val toolDependencies: SetProperty<DefaultKotlinNpmDependency>
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val transitiveArtifacts: ConfigurableFileCollection
    @get:Internal
    abstract val packageJsonHandlers: ListProperty<Action<PackageJson>>
    @get:Input
    val packageJsonInputHandlers: Provider<PackageJson>
        get() = packageJsonHandlers.map { handlers ->
            PackageJson(fakePackageJsonValue, fakePackageJsonValue).apply {
                handlers.forEach { it.execute(this) }
            }
        }
}

private fun disambiguateDependencies(
    moduleName: String,
    direct: Collection<KotlinNpmDependency>,
    others: Collection<KotlinNpmDependency>,
    logger: Logger,
): Collection<KotlinNpmDependency> {
    val unique = others.groupBy(KotlinNpmDependency::name)
        .filterKeys { name -> direct.none { it.name == name } }
        .mapNotNull { (_, dependencies) ->
            dependencies.maxByOrNull { SemVer.from(it.version, true) }?.also { selected ->
                if (dependencies.size > 1) {
                    logger.warn("Transitive npm dependency version clash for $moduleName: $dependencies; selected $selected")
                }
            }
        }
    return direct + unique
}

private fun PackageJson.npmDependencies(): List<KotlinNpmDependency> {
    fun scope(scope: KotlinNpmDependency.Scope, dependencies: Map<String, String>) =
        dependencies.map { (name, version) -> DefaultKotlinNpmDependency(name, version, scope) }
    return scope(KotlinNpmDependency.Scope.NORMAL, dependencies) +
            scope(KotlinNpmDependency.Scope.PEER, peerDependencies) +
            scope(KotlinNpmDependency.Scope.OPTIONAL, optionalDependencies)
}

private fun KotlinNpmDependency.toDeclaration(): NpmDependencyDeclaration = NpmDependencyDeclaration(
    scope = when (scope) {
        KotlinNpmDependency.Scope.NORMAL -> NpmDependencyScopeDeprecated.NORMAL
        KotlinNpmDependency.Scope.DEV -> NpmDependencyScopeDeprecated.DEV
        KotlinNpmDependency.Scope.OPTIONAL -> NpmDependencyScopeDeprecated.OPTIONAL
        KotlinNpmDependency.Scope.PEER -> NpmDependencyScopeDeprecated.PEER
    },
    name = name,
    version = version,
)

interface KotlinNpmDependency {
    val name: String
    val version: String
    val scope: Scope

    enum class Scope { NORMAL, DEV, OPTIONAL, PEER }
}

internal data class DefaultKotlinNpmDependency(
    override val name: String,
    override val version: String,
    override val scope: KotlinNpmDependency.Scope,
) : KotlinNpmDependency, Serializable {
    override fun toString(): String = "$name@$version"
}
