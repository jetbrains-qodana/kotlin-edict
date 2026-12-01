package org.jetbrains.kotlin.gradle.targets.js.swc

import org.gradle.api.DefaultTask
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig.Mode

@CacheableTask
internal abstract class GenerateSwcConfig : DefaultTask() {
    @get:Input
    abstract val esTarget: Property<String>
}
