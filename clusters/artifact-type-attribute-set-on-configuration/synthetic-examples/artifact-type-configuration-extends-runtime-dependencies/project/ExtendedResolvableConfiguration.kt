package org.jetbrains.kotlin.gradle.targets.wasm.component.internal

import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.type.ArtifactTypeDefinition
import org.gradle.api.attributes.Category
import org.jetbrains.kotlin.gradle.plugin.categoryByName
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinUsages
import org.jetbrains.kotlin.gradle.plugin.usesPlatformOf
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.utils.maybeCreateResolvable
import org.jetbrains.kotlin.gradle.utils.setInvisibleIfSupported

private fun createWitResolvableConfiguration(
    compilation: KotlinJsIrCompilation,
    runtimeDependencyConfiguration: Configuration?,
    witConfigurationName: String,
) {
    val target = compilation.target
    val project = target.project
    val witConfiguration = compilation.project.configurations.maybeCreateResolvable(witConfigurationName) {
        description = "Resolves WIT declarations."
        setInvisibleIfSupported()
        KotlinUsages.configureProducerRuntimeUsage(this, target)
        attributes.attribute(Category.CATEGORY_ATTRIBUTE, project.categoryByName(Category.LIBRARY))
        attributes.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, KOTLIN_WASM_WIT_ARTIFACT_TYPE)

        usesPlatformOf(target)
    }

    witConfiguration.extendsFrom(runtimeDependencyConfiguration)
}
