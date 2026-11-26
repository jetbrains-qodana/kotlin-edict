package org.jetbrains.kotlin.gradle.targets.wasm.component

import org.gradle.api.artifacts.type.ArtifactTypeDefinition
import org.gradle.api.file.FileCollection
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.wasm.component.internal.KOTLIN_WASM_WIT_ARTIFACT_TYPE

private fun selectWitDirectories(compilation: KotlinJsIrCompilation): FileCollection {
    val project = compilation.target.project
    return project.configurations.findByName(compilation.runtimeDependencyConfigurationName).incoming
        .artifactView {
            it.attributes {
                it.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, KOTLIN_WASM_WIT_ARTIFACT_TYPE)
            }
        }.files
}
