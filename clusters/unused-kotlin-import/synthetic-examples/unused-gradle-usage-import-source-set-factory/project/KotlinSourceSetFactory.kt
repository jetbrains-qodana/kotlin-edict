package org.jetbrains.kotlin.gradle.plugin.sources

import org.gradle.api.NamedDomainObjectFactory
import org.gradle.api.Project
import org.gradle.api.attributes.Usage
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet

internal abstract class KotlinSourceSetFactory<T : KotlinSourceSet> internal constructor(
    protected val project: Project,
) : NamedDomainObjectFactory<KotlinSourceSet> {
    abstract val itemClass: Class<T>
}
