package org.jetbrains.kotlin.incremental

import org.jetbrains.kotlin.codegen.forTestCompile.ForTestCompileRuntime
import org.jetbrains.kotlin.incremental.testingUtils.BuildLogFinder
import org.jetbrains.kotlin.test.util.KtTestUtil
import java.io.File

abstract class AbstractIncrementalK2FirICJvmCompilerRunnerTest : AbstractIncrementalJvmCompilerRunnerTest() {
    override fun createCompilerArguments(destinationDir: File, testDir: File): K2JVMCompilerArguments =
        super.createCompilerArguments(destinationDir, testDir).apply {
            languageVersion = "2.0"
            useFirIC = true
            useFirLT = true
        }
}

abstract class AbstractIncrementalJvmCompilerRunnerTest : AbstractIncrementalCompilerRunnerTestBase<K2JVMCompilerArguments>() {
    override fun createCompilerArguments(destinationDir: File, testDir: File): K2JVMCompilerArguments =
        K2JVMCompilerArguments().apply {
            moduleName = testDir.name
            destination = destinationDir.path
            classpath = compileClasspath
        }

    private val compileClasspath = listOf(
        ForTestCompileRuntime.runtimeJarForTests(), KtTestUtil.getAnnotationsJar(),
    ).joinToString(File.pathSeparator) { it.absolutePath }
}

abstract class AbstractIncrementalCompilerRunnerTestBase<Args : CommonCompilerArguments> {
    protected abstract fun createCompilerArguments(destinationDir: File, testDir: File): Args
}

class K2JVMCompilerArguments : CommonCompilerArguments() {
    var moduleName: String? = null
    var destination: String? = null
    var classpath: String? = null
}

abstract class CommonCompilerArguments : CommonToolArguments() {
    var languageVersion: String? = null
    var useFirIC: Boolean = false
        set(value) {
            checkFrozen()
            field = value
        }

    @all:Deprecated("The light tree mode is enabled by default, and it will become the only available mode in one of the future releases.")
    var useFirLT: Boolean = true
        set(value) {
            checkFrozen()
            field = value
        }
}

abstract class CommonToolArguments {
    private var frozen: Boolean = false
    protected fun checkFrozen() { check(!frozen) }
}
