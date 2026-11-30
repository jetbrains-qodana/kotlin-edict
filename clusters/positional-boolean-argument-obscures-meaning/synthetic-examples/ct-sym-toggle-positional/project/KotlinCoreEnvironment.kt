@file:Suppress("DEPRECATION", "DEPRECATION_ERROR")

package org.jetbrains.kotlin.cli.jvm.compiler

import com.intellij.core.JavaCoreProjectEnvironment
import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.psi.search.GlobalSearchScope
import org.jetbrains.kotlin.cli.jvm.index.JvmDependenciesDynamicCompoundIndex
import org.jetbrains.kotlin.cli.jvm.index.JvmDependenciesIndex
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.JVMConfigurationKeys
import org.jetbrains.kotlin.config.perfManager
import org.jetbrains.kotlin.jvm.environment.JvmClasspath
import org.jetbrains.kotlin.load.kotlin.VirtualFileFinder
import org.jetbrains.kotlin.load.kotlin.VirtualFileFinderFactory
import org.jetbrains.kotlin.util.PerformanceManager
import org.jetbrains.kotlin.CoreEnvironmentDeprecation
import org.jetbrains.kotlin.K1Deprecation

@OptIn(K1Deprecation::class, CoreEnvironmentDeprecation::class)
class KotlinCoreEnvironment private constructor(
    val projectEnvironment: ProjectEnvironment,
    val configuration: CompilerConfiguration,
    configFiles: EnvironmentConfigFiles
) {
    class ProjectEnvironment(
        disposable: Disposable,
        applicationEnvironment: KotlinCoreApplicationEnvironment,
        configuration: CompilerConfiguration
    ) : KotlinCoreProjectEnvironment(disposable, applicationEnvironment)

    private val rootsIndex: JvmDependenciesDynamicCompoundIndex

    init {
        val project = projectEnvironment.project
        val releaseTarget = configuration.get(JVMConfigurationKeys.JDK_RELEASE)
        rootsIndex = JvmDependenciesDynamicCompoundIndex(shouldOnlyFindFirstClass = true)
        val perfManager = configuration.perfManager
        val fileFinderFactory = CliVirtualFileFinderFactory(rootsIndex, releaseTarget != null, perfManager)
        project.registerService(VirtualFileFinderFactory::class.java, fileFinderFactory)
    }
}

open class KotlinCoreProjectEnvironment(
    disposable: Disposable,
    applicationEnvironment: KotlinCoreApplicationEnvironment
) : JavaCoreProjectEnvironment(disposable, applicationEnvironment)

class CliVirtualFileFinderFactory(
    val index: JvmDependenciesIndex,
    val enableSearchInCtSym: Boolean,
    private val perfManager: PerformanceManager?,
) : VirtualFileFinderFactory {
    override fun create(scope: GlobalSearchScope): VirtualFileFinder = TODO()

    fun create(classpath: JvmClasspath): CliVirtualFileFinder = TODO()

    override fun create(project: Project): VirtualFileFinder = create(GlobalSearchScope.allScope(project))
}
