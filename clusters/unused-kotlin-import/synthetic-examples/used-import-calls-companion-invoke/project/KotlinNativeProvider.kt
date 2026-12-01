package org.jetbrains.kotlin.gradle.targets.native.toolchain

import org.jetbrains.kotlin.gradle.plugin.PropertiesProvider

private fun nativeDistributionType(project: org.gradle.api.Project) = PropertiesProvider(project).nativeDistributionType
