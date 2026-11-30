@file:Suppress("TYPEALIAS_EXPANSION_DEPRECATION")
@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)

package org.jetbrains.kotlin.gradle.targets.web.npm.shared

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.logging.Logger
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.internal.json.KgpJson
import org.jetbrains.kotlin.gradle.targets.js.npm.NpmDependencyDeclaration
import org.jetbrains.kotlin.gradle.targets.js.npm.NpmDependencyScopeDeprecated
import org.jetbrains.kotlin.gradle.targets.js.npm.NpmProject
import org.jetbrains.kotlin.gradle.targets.js.npm.PackageJsonDependencies
import org.jetbrains.kotlin.gradle.targets.js.npm.SemVer
import org.jetbrains.kotlin.gradle.targets.js.npm.isCompatibleArchive
import org.jetbrains.kotlin.gradle.targets.js.npm.packageJson
import java.io.File
import java.io.Serializable
import java.util.zip.ZipFile

@CacheableTask
internal abstract class KotlinSharedPackageJsonTask : DefaultTask() {
    @get:Nested
    abstract val compilations: ListProperty<CompilationPackageJsonInputs>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val outputDirectory = outputDirectory.get().asFile

        compilations.get().forEach { compilation ->
            val moduleName = compilation.moduleName.get()
            val direct = compilation.directDependencies.get()
            val others = compilation.toolDependencies.get() + compilation.transitiveArtifacts.files.flatMap { it.collectNpmDependencies() }

            packageJson(
                name = moduleName,
                version = compilation.packageVersion.get(),
                main = compilation.main.get(),
                types = compilation.types.orNull,
                npmDependencies = disambiguateDependencies(
                    direct.map { it.toDeclaration() },
                    others.map { it.toDeclaration() },
                    logger,
                    moduleName,
                ),
                packageJsonHandlers = emptyList(),
            ).saveTo(outputDirectory.resolve(moduleName).resolve(NpmProject.PACKAGE_JSON))
        }
    }

    private fun File.collectNpmDependencies(): Collection<KotlinNpmDependency> {
        val packageJsonText = when {
            name == NpmProject.PACKAGE_JSON -> readText()
            isCompatibleArchive -> ZipFile(this).use { zip ->
                zip.getEntry(NpmProject.PACKAGE_JSON)
                    ?.let { zip.getInputStream(it).reader().use { reader -> reader.readText() } }
            }
            else -> null
        } ?: return emptyList()

        return KgpJson.default.decodeFromString<PackageJsonDependencies>(packageJsonText).npmDependencies()
    }
}

internal abstract class CompilationPackageJsonInputs {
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
}

@org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
interface KotlinNpmDependency {
    val name: String
    val version: String
    val scope: Scope

    enum class Scope {
        NORMAL,
        DEV,
        OPTIONAL,
        PEER
    }
}

internal data class DefaultKotlinNpmDependency(
    override val name: String,
    override val version: String,
    override val scope: KotlinNpmDependency.Scope,
) : KotlinNpmDependency, Serializable {
    override fun toString(): String = "$name@$version"
}

private fun PackageJsonDependencies.npmDependencies(): List<KotlinNpmDependency> {
    fun scope(scope: KotlinNpmDependency.Scope, dependencies: Map<String, String>) =
        dependencies.map { (name, version) -> DefaultKotlinNpmDependency(name, version, scope) }

    return scope(KotlinNpmDependency.Scope.NORMAL, dependencies) +
            scope(KotlinNpmDependency.Scope.PEER, peerDependencies) +
            scope(KotlinNpmDependency.Scope.OPTIONAL, optionalDependencies)
}

private fun KotlinNpmDependency.toDeclaration(): NpmDependencyDeclaration =
    NpmDependencyDeclaration(
        scope = when (scope) {
            KotlinNpmDependency.Scope.NORMAL -> NpmDependencyScopeDeprecated.NORMAL
            KotlinNpmDependency.Scope.DEV -> NpmDependencyScopeDeprecated.DEV
            KotlinNpmDependency.Scope.OPTIONAL -> NpmDependencyScopeDeprecated.OPTIONAL
            KotlinNpmDependency.Scope.PEER -> NpmDependencyScopeDeprecated.PEER
        },
        name = name,
        version = version,
    )

private fun disambiguateDependencies(
    direct: Collection<NpmDependencyDeclaration>,
    others: Collection<NpmDependencyDeclaration>,
    logger: Logger,
    compilationDisambiguatedName: String,
): Collection<NpmDependencyDeclaration> {
    val unique = others.groupBy(NpmDependencyDeclaration::name)
        .filterKeys { name -> direct.none { it.name == name } }
        .mapNotNull { (_, dependencies) ->
            dependencies.maxByOrNull { dependency ->
                SemVer.from(dependency.version, true)
            }?.also { selected ->
                if (dependencies.size > 1) {
                    logger.warn(
                        """
                        Transitive npm dependency version clash for compilation "$compilationDisambiguatedName"
                            Candidates:
                            ${dependencies.joinToString("\n") { "\t\t" + it.name + "@" + it.version }}
                            Selected:
                                ${selected.name}@${selected.version}
                        """.trimIndent()
                    )
                }
            }
        }
    return direct + unique
}
