package org.jetbrains.kotlin.gradle.targets.web.npm.shared

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import java.io.Serializable

@CacheableTask
internal abstract class KotlinSharedPackageJsonTask : DefaultTask() {
    /** One entry per compilation; `@Nested` fingerprints each entry's own annotated properties. */
    @get:Nested
    abstract val compilationsDependencies: ListProperty<CompilationNpmDependencies>
}

internal abstract class CompilationNpmDependencies {
    @get:Input
    abstract val moduleName: Property<String>

    @get:Input
    abstract val directDependencies: SetProperty<DefaultKotlinNpmDependency>

    @get:Input
    abstract val toolDependencies: SetProperty<DefaultKotlinNpmDependency>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val transitiveArtifacts: ConfigurableFileCollection
}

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
