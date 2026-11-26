package org.jetbrains.kotlin.gradle.targets.wasm.component.internal

import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.type.ArtifactTypeDefinition
import org.gradle.api.attributes.Category
import org.jetbrains.kotlin.gradle.plugin.categoryByName
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinUsages
import org.jetbrains.kotlin.gradle.plugin.usesPlatformOf
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.wasm.component.WIT_DIRECTORY_NAME
import org.jetbrains.kotlin.gradle.utils.maybeCreateConsumable
import org.jetbrains.kotlin.gradle.utils.setInvisibleIfSupported

private fun createWitOutputConsumableConfiguration(
    compilation: KotlinJsIrCompilation,
    runtimeDependencyConfiguration: Configuration?,
    witOutputConfigurationName: String,
) {
    val target = compilation.target
    val project = target.project

    val witOutputConfiguration = project.configurations.maybeCreateConsumable(witOutputConfigurationName) {
        description = "Consumable configuration with WIT declarations."
        setInvisibleIfSupported()
        KotlinUsages.configureProducerRuntimeUsage(this, target)
        attributes.attribute(Category.CATEGORY_ATTRIBUTE, project.categoryByName(Category.LIBRARY))
        attributes.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, KOTLIN_WASM_WIT_ARTIFACT_TYPE)
        usesPlatformOf(target)
    }

    project.artifacts.add(
        witOutputConfigurationName,
        project.layout.projectDirectory.dir(WIT_DIRECTORY_NAME)
    )

    witOutputConfiguration.extendsFrom(runtimeDependencyConfiguration)
}
