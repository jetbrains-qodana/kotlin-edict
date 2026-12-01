package org.jetbrains.kotlin.gradle.plugin.ide

import org.gradle.api.DefaultTask
import org.gradle.api.artifacts.result.DependencyResult
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "Used for debugging/diagnostic purpose.")
internal abstract class IdeResolveDependenciesTask : DefaultTask()
