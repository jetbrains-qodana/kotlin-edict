package org.jetbrains.kotlin.gradle.tasks

import org.gradle.api.Project
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Internal
import org.jetbrains.kotlin.gradle.utils.*
import org.jetbrains.kotlin.gradle.utils.kotlinSessionsDir
import java.io.File
import javax.inject.Inject

abstract class GradleSessionsDirImportExample @Inject constructor(
    objectFactory: ObjectFactory,
    project: Project,
) {
    @get:Internal
    val sessionsDir: Provider<File> = objectFactory
        .property(project.kotlinSessionsDir)
}
