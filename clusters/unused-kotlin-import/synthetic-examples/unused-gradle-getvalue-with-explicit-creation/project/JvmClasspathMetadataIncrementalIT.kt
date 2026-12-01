package org.jetbrains.kotlin.gradle.mpp

import org.gradle.kotlin.dsl.getValue
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

private fun setupTwoCommonModulesProject(kotlin: KotlinMultiplatformExtension) = with(kotlin) {
    val sourceSets = sourceSets
    val intermediateMain = sourceSets.create("intermediateMain")
    intermediateMain.dependsOn(sourceSets.commonMain.get())
}
