package org.jetbrains.kotlin.gradle.targets.js.ir

import org.gradle.api.Project
import org.gradle.language.base.plugins.LifecycleBasePlugin
import org.jetbrains.kotlin.gradle.utils.named

private fun assembleTaskProvider(project: Project) = project.tasks.named(LifecycleBasePlugin.ASSEMBLE_TASK_NAME)
