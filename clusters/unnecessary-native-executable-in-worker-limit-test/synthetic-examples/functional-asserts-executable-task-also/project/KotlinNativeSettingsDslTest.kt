package org.jetbrains.kotlin.gradle.unitTests

import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.InternalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink
import org.jetbrains.kotlin.gradle.util.buildProjectWithMPP
import org.jetbrains.kotlin.gradle.util.kotlin
import org.jetbrains.kotlin.gradle.util.maxParallelUsagesOf
import org.jetbrains.kotlin.internal.compilerRunner.native.KotlinNativeSettingsDslImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalKotlinGradlePluginApi::class, InternalKotlinGradlePluginApi::class)
class KotlinNativeSettingsDslTest {
    @Test
    fun `settings register a worker limit alongside the executable link task`() {
        val project = nativeProject()

        assertEquals(4, project.maxParallelUsagesOf<KotlinNativeLink>())
        assertTrue("linkDebugExecutableLinuxX64" in project.tasks.names)
    }

    private fun nativeProject(): Project {
        val project = buildProjectWithMPP(preApplyCode = {
            val dsl = KotlinNativeSettingsDslImpl(objects, providers, gradle)
            dsl.linkMaxWorkers.set(4)
            dsl.registerParallelismLimitServices()
        }) {
            kotlin {
                linuxX64 { binaries.executable() }
            }
        }
        project.evaluate()
        return project
    }
}
