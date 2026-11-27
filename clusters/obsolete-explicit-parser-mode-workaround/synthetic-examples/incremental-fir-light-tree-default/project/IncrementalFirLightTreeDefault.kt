package org.jetbrains.kotlin.incremental

import org.jetbrains.kotlin.cli.common.arguments.Argument
import org.jetbrains.kotlin.cli.common.arguments.Freezable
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
        }
}

abstract class AbstractIncrementalCompilerRunnerTestBase<Args : CommonCompilerArguments> {
    protected abstract fun createCompilerArguments(destinationDir: File, testDir: File): Args
}

class K2JVMCompilerArguments : CommonCompilerArguments() {
    var destination: String? = null
}

abstract class CommonCompilerArguments : Freezable() {
    var languageVersion: String? = null
    var moduleName: String? = null
    var useFirIC: Boolean = false
        set(value) {
            checkFrozen()
            field = value
        }

    @all:Deprecated("The light tree mode is enabled by default, and it will become the only available mode in one of the future releases.")
    @Argument(value = "-Xuse-fir-lt", description = "Compile using the LightTree parser with the frontend IR.", deprecatedVersion = "2.4.20")
    var useFirLT: Boolean = true
        set(value) {
            checkFrozen()
            field = value
        }
}
