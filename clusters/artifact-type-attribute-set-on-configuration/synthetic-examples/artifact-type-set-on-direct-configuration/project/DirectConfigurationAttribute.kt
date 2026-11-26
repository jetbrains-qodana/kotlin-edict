package org.jetbrains.kotlin.gradle.edictfeedback

import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.type.ArtifactTypeDefinition

internal fun requestJars2x1(configuration: Configuration) {
    configuration.attributes.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "jar1")
}
