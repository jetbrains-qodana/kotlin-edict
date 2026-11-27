package org.jetbrains.kotlin.konan.test.klib

import org.jetbrains.kotlin.buildtools.api.arguments.ExperimentalCompilerArgument
import org.jetbrains.kotlin.buildtools.api.arguments.enums.VerifyIrMode
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.common.arguments.K2NativeCompilerArguments
import org.jetbrains.kotlin.cli.common.arguments.cliArgument
import org.jetbrains.kotlin.config.nativeBinaryOptions.BinaryOptions
import org.jetbrains.kotlin.config.nativeBinaryOptions.RuntimeAssertsMode
import org.jetbrains.kotlin.konan.test.blackbox.support.AssertionsMode
import org.jetbrains.kotlin.konan.test.blackbox.support.LoggedData
import org.jetbrains.kotlin.konan.test.blackbox.support.TestDirectives.ASSERTIONS_MODE
import org.jetbrains.kotlin.konan.test.blackbox.support.TestDirectives.FREE_COMPILER_ARGS
import org.jetbrains.kotlin.konan.test.blackbox.support.group.collectToggledCheckers
import org.jetbrains.kotlin.konan.test.blackbox.support.settings.CacheMode
import org.jetbrains.kotlin.konan.test.blackbox.support.settings.KotlinNativeHome
import org.jetbrains.kotlin.konan.test.blackbox.support.settings.KotlinNativeTargets
import org.jetbrains.kotlin.konan.test.blackbox.support.settings.OptimizationMode
import org.jetbrains.kotlin.konan.test.blackbox.support.settings.withPlatformLibs
import org.jetbrains.kotlin.konan.test.blackbox.testRunSettings
import org.jetbrains.kotlin.test.GroupingStageInputArtifact
import org.jetbrains.kotlin.test.directives.NativeEnvironmentConfigurationDirectives.WITH_PLATFORM_LIBS
import org.jetbrains.kotlin.test.klib.CustomKlibCompilerException
import org.jetbrains.kotlin.test.model.*
import org.jetbrains.kotlin.test.services.*
import org.jetbrains.kotlin.utils.addToStdlib.ifNotEmpty
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import kotlin.time.Duration
import kotlin.time.measureTimedValue

class NativeExecutableWithCompilerCall(
    executable: File,
    val loggedCompilerCall: LoggedData.CompilerCall,
) : BinaryArtifacts.Native(executable)

class NativeCompilerSecondStageFacade private constructor(
    val testServices: TestServices,
    private val customNativeCompilerSettings: CustomNativeCompilerSettings,
) {
    class Grouping(
        val testServices: TestServices,
        private val customNativeCompilerSettings: CustomNativeCompilerSettings,
        private val isCompatibilityTesting: Boolean,
    ) : AbstractGroupingStageTestFacade<GroupingStageInputArtifact, BinaryArtifacts.Native>() {
        override fun transform(inputArtifact: GroupingStageInputArtifact): BinaryArtifacts.Native {
            val servicesOfSomeModule = inputArtifact.nonGroupingStageOutputs.first().testServices
            val someModule = servicesOfSomeModule.moduleStructure.modules.last()
            var someLibrary: File? = null
            val freeArgs = someModule.directives[FREE_COMPILER_ARGS]
            val regularDependencies = mutableSetOf<String>()
            val friendDependencies = mutableSetOf<String>()
            val mainLibraries = mutableListOf<String>()
            val facade = NativeCompilerSecondStageFacade(testServices, customNativeCompilerSettings)
            for (output in inputArtifact.nonGroupingStageOutputs) {
                val services = output.testServices
                val mainModule = services.moduleStructure.modules.last()
                val (regular, friend) = mainModule.collectDependencies(services, CompilationStage.SECOND)
                regularDependencies += regular
                friendDependencies += friend
                val mainLibrary = services.artifactsProvider.getArtifact(mainModule, ArtifactKinds.KLib).outputFile
                mainLibraries += mainLibrary.absolutePath
                if (someLibrary == null) someLibrary = mainLibrary
            }

            val moduleNameHash = someModule.name.hashCode().toHexString()
            val environment = LoggedData.JVMEnvironment()
            @OptIn(ExperimentalCompilerArgument::class)
            val (exitCode, output, executableFile, compilerArgs, duration) = facade.runCli(
                dirName = someLibrary!!.resolveSibling(moduleNameHash).absolutePath,
                executableFileName = "$moduleNameHash.${facade.executableExtension}",
                fileCheckStage = someModule.fileCheckStage(),
                regularDependencies = regularDependencies,
                friendDependencies = friendDependencies,
                mainLibraries = mainLibraries,
                enableAssertions = AssertionsMode.ALWAYS_DISABLE !in someModule.directives[ASSERTIONS_MODE],
                withPlatformLibs = someModule.directives.contains(WITH_PLATFORM_LIBS),
                freeArgs = freeArgs + irCheckersArguments(someModule) + "-Xklib-duplicated-unique-name-strategy=allow-all-with-warning",
                verifyIrMode = if (isCompatibilityTesting) VerifyIrMode.NONE else VerifyIrMode.ERROR,
            )
            val compilerOutput = output.toString(Charsets.UTF_8.name())
            val loggedCompilerCall = LoggedData.CompilationToolCall(
                toolName = "COMPILER",
                input = null,
                parameters = LoggedData.CompilerParameters(KotlinNativeHome(facade.nativeHome), compilerArgs.toTypedArray(), environment),
                exitCode = exitCode,
                toolOutput = compilerOutput,
                toolOutputHasErrors = exitCode != ExitCode.OK,
                duration = duration,
            )
            if (exitCode == ExitCode.OK) {
                // Successfully compiled. Return the artifact along with the log of the compiler call.
                return NativeExecutableWithCompilerCall(executableFile, loggedCompilerCall)
            } else {
                throw CustomKlibCompilerException(exitCode, compilerOutput, loggedCompilerCall.toString())
            }
        }

        override val inputKind: TestArtifactKind<GroupingStageInputArtifact> get() = GroupingStageInputArtifact.Kind
        override val outputKind: TestArtifactKind<BinaryArtifacts.Native> get() = ArtifactKinds.Native
    }

    val testRunSettings = testServices.testRunSettings
    val cacheMode = testRunSettings.get<CacheMode>()
    val optimizationMode = testRunSettings.get<OptimizationMode>()
    val optimizationArgument = if (optimizationMode == OptimizationMode.OPT)
        K2NativeCompilerArguments::optimization
    else
        K2NativeCompilerArguments::debug
    val nativeHome = customNativeCompilerSettings.nativeHome
    val kotlinNativeTargets = testRunSettings.get<KotlinNativeTargets>()
    val withPlatformLibs = testRunSettings.withPlatformLibs
    val executableExtension: String
        get() = if (System.getProperty("os.name").lowercase().startsWith("windows")) "exe" else "kexe"

    data class CliRunResult(
        val exitCode: ExitCode,
        val output: ByteArrayOutputStream,
        val executableFile: File,
        val compilerArgs: List<String>,
        val duration: Duration,
    )

    @OptIn(ExperimentalCompilerArgument::class)
    fun runCli(
        dirName: String,
        executableFileName: String,
        fileCheckStage: String?,
        regularDependencies: Set<String>,
        friendDependencies: Set<String>,
        mainLibraries: List<String>,
        enableAssertions: Boolean,
        withPlatformLibs: Boolean,
        freeArgs: List<String>,
        verifyIrMode: VerifyIrMode,
    ): CliRunResult {
        val executableFile = testServices.temporaryDirectoryManager.getOrCreateTempDirectory(dirName).resolve(executableFileName)
        val compilerArgs = buildList {
            addAll(listOf(K2NativeCompilerArguments::kotlinHome.cliArgument, nativeHome.absolutePath))
            add(optimizationArgument.cliArgument)
            add(K2NativeCompilerArguments::binaryOptions.cliArgument("${BinaryOptions.runtimeAssertionsMode}=${RuntimeAssertsMode.PANIC}"))
            add(K2NativeCompilerArguments::verifyIr.cliArgument(verifyIrMode.name))
            add(K2NativeCompilerArguments::llvmVariant.cliArgument("dev"))
            addAll(listOf(K2NativeCompilerArguments::produce.cliArgument, "program"))
            addAll(listOf(K2NativeCompilerArguments::outputName.cliArgument, executableFile.path))
            add(K2NativeCompilerArguments::generateTestRunner.cliArgument)
            add(K2NativeCompilerArguments::testDumpOutputPath.cliArgument(executableFile.resolveSibling("${executableFile.name}.dump").path))
            addAll(mainLibraries.map { K2NativeCompilerArguments::includes.cliArgument(it) })
            if (cacheMode.useStaticCacheForDistributionLibraries) {
                add(K2NativeCompilerArguments::autoCacheableFrom.cliArgument(nativeHome.resolve("klib").absolutePath))
                add(K2NativeCompilerArguments::binaryOptions.cliArgument("${BinaryOptions.enableReleaseBinaryCache}=true"))
            }
            if (enableAssertions) add(K2NativeCompilerArguments::enableAssertions.cliArgument)
            addAll(listOf(K2NativeCompilerArguments::target.cliArgument, kotlinNativeTargets.testTarget.name))
            if (!(this@NativeCompilerSecondStageFacade.withPlatformLibs || withPlatformLibs)) {
                add(K2NativeCompilerArguments::nodefaultlibs.cliArgument)
            }
            addAll(customNativeCompilerSettings.provisionedXcodeArgs)
            for (dependency in regularDependencies + friendDependencies) {
                addAll(listOf(K2NativeCompilerArguments::libraries.cliArgument, dependency))
            }
            val friendModules = friendDependencies.joinToString(File.pathSeparator)
            if (friendModules.isNotEmpty()) {
                addAll(listOf(K2NativeCompilerArguments::friendModules.cliArgument, friendModules))
            }
            addAll(freeArgs)
            if (fileCheckStage != null) {
                add(K2NativeCompilerArguments::saveLlvmIrAfter.cliArgument(fileCheckStage))
                add(K2NativeCompilerArguments::saveLlvmIrDirectory.cliArgument(executableFile.resolveSibling("out.$fileCheckStage.ll").parent))
            }
        }
        val compilerOutput = ByteArrayOutputStream()
        val (exitCode, duration) = PrintStream(compilerOutput).use { printStream ->
            measureTimedValue { customNativeCompilerSettings.compiler.callCompiler(printStream, compilerArgs) }
        }
        return CliRunResult(exitCode, compilerOutput, executableFile, compilerArgs, duration)
    }
}

private fun TestModule.fileCheckStage(): String? = directives[org.jetbrains.kotlin.konan.test.blackbox.support.TestDirectives.FILECHECK_STAGE].singleOrNull()

private fun irCheckersArguments(module: TestModule): List<String> {
    val (additional, disabled) = module.directives.collectToggledCheckers()
    val additionalArgs = additional.ifNotEmpty { "-Xadditional-ir-checkers=" + additional.joinToString(",") }
    val disabledArgs = disabled.ifNotEmpty { "-Xdisable-ir-checkers=" + disabled.joinToString(",") }
    return listOfNotNull(additionalArgs, disabledArgs)
}
