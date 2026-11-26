package org.jetbrains.kotlin.gradle.targets.web.npm.shared

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.jetbrains.kotlin.gradle.npm.DefaultKotlinNpmDependency

@CacheableTask
internal abstract class KotlinSharedPackageJsonTask : DefaultTask() {
    /** One entry per compilation; `@Nested` fingerprints each entry's own annotated properties. */
    @get:Nested
    abstract val compilationsDependencies: ListProperty<CompilationNpmDependencies>
}

internal abstract class CompilationNpmDependencies {
    @get:Input
    abstract val directDependencies: SetProperty<DefaultKotlinNpmDependency>

    @get:Input
    abstract val toolDependencies: SetProperty<DefaultKotlinNpmDependency>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val transitiveArtifacts: ConfigurableFileCollection
}
