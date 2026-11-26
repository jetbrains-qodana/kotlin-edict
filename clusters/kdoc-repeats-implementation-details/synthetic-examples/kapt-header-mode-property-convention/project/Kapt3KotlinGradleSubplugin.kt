package org.jetbrains.kotlin.gradle.internal.kapt.example

import org.gradle.api.Project
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.internal.properties.PropertiesBuildService.BooleanGradleProperty
import org.jetbrains.kotlin.gradle.internal.properties.propertiesService
import org.jetbrains.kotlin.gradle.utils.propertyWithConvention
import javax.inject.Inject

/** Gradle properties are the conventions of the corresponding [KaptExtension] properties; an explicit DSL value wins. */
internal fun KaptExtension.applyPropertyConventions(project: Project): KaptExtension = apply {
    headerMode.convention(KaptProperties.isHeaderMode(project))
}

interface KaptExtensionConfig {
    val headerMode: Property<Boolean>
}

open class KaptExtension @Inject constructor(objectFactory: ObjectFactory) : KaptExtensionConfig {
    override val headerMode: Property<Boolean> = objectFactory.propertyWithConvention(false)
}

internal object KaptProperties {
    private val KAPT_HEADER_MODE = BooleanGradleProperty("kapt.header.mode", false)

    fun isHeaderMode(project: Project): Provider<Boolean> = project.propertiesService.flatMap {
        it.typedProperty(KAPT_HEADER_MODE, project)
    }
}
