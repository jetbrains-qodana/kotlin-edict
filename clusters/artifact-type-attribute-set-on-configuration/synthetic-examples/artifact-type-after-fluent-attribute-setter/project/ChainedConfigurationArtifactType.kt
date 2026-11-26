package org.jetbrains.kotlin.gradle.targets.wasm.component.internal

import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.type.ArtifactTypeDefinition
import org.gradle.api.attributes.Category

private fun configureChainedArtifactType(configuration: Configuration, category: Category) {
    configuration.attributes
        .attribute(Category.CATEGORY_ATTRIBUTE, category)
        .attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "jar")
}
