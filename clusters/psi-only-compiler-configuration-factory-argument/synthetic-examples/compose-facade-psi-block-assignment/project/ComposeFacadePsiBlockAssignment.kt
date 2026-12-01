package androidx.compose.compiler.plugins.kotlin.facade

import androidx.compose.compiler.plugins.kotlin.ComposePluginRegistrar
import androidx.compose.compiler.plugins.kotlin.TestsCompilerError
import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.util.text.StringUtilRt
import com.intellij.openapi.vfs.StandardFileSystems
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.psi.PsiFileFactory
import com.intellij.psi.impl.PsiFileFactoryImpl
import com.intellij.testFramework.LightVirtualFile
import org.jetbrains.kotlin.CoreEnvironmentDeprecation
import org.jetbrains.kotlin.KtPsiSourceElement
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSourceLocation
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.common.messages.SyntaxErrorReporter
import org.jetbrains.kotlin.cli.create
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.cli.jvm.compiler.VfsBasedProjectEnvironment
import org.jetbrains.kotlin.cli.jvm.compiler.javaInterop
import org.jetbrains.kotlin.cli.parseTreeKind
import org.jetbrains.kotlin.compiler.plugin.getCompilerExtensions
import org.jetbrains.kotlin.config.*
import org.jetbrains.kotlin.diagnostics.KtDiagnosticWithSource
import org.jetbrains.kotlin.diagnostics.PsiDiagnosticUtils
import org.jetbrains.kotlin.diagnostics.impl.BaseDiagnosticsCollector
import org.jetbrains.kotlin.diagnostics.impl.DiagnosticsCollectorImpl
import org.jetbrains.kotlin.fir.DependencyListForCliModule
import org.jetbrains.kotlin.fir.FirModuleData
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.FirSourceModuleData
import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrar
import org.jetbrains.kotlin.fir.pipeline.AllModulesFrontendOutput
import org.jetbrains.kotlin.fir.pipeline.buildResolveAndCheckFirFromKtFiles
import org.jetbrains.kotlin.fir.resolve.providers.impl.FirBuiltinSyntheticFunctionInterfaceProvider
import org.jetbrains.kotlin.fir.resolve.providers.impl.syntheticFunctionInterfacesSymbolProvider
import org.jetbrains.kotlin.fir.session.FirJvmSessionFactory
import org.jetbrains.kotlin.fir.session.KmpModuleKind
import org.jetbrains.kotlin.idea.KotlinLanguage
import org.jetbrains.kotlin.jvm.environment.JvmClasspath
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.platform.CommonPlatforms
import org.jetbrains.kotlin.platform.jvm.JvmPlatforms
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.syntax.PsiParseTreeKind
import java.nio.charset.StandardCharsets

class SourceFile(
    val name: String,
    val source: String,
    private val ignoreParseErrors: Boolean = false,
    val path: String = "",
) {
    fun toKtFile(project: Project): KtFile {
        val shortName = name.substringAfterLast('/').substringAfterLast('\\')
        val virtualFile = object : LightVirtualFile(shortName, KotlinLanguage.INSTANCE, StringUtilRt.convertLineSeparators(source)) {
            override fun getPath(): String = "${this@SourceFile.path}/$name"
        }
        virtualFile.charset = StandardCharsets.UTF_8
        val factory = PsiFileFactory.getInstance(project) as PsiFileFactoryImpl
        val ktFile = factory.trySetupPsiForFile(virtualFile, KotlinLanguage.INSTANCE, true, false) as KtFile
        if (!ignoreParseErrors) {
            try {
                SyntaxErrorReporter.reportSyntaxErrors(ktFile) { element, _ ->
                    throw IllegalArgumentException(
                        element.errorDescription + "; looking at " +
                                element.node.elementType + " '" + element.text + PsiDiagnosticUtils.atLocation(element)
                    )
                }
            } catch (exception: Exception) {
                throw TestsCompilerError(exception)
            }
        }
        return ktFile
    }
}

interface AnalysisResult {
    data class Diagnostic(val factoryName: String, val textRanges: List<TextRange>)

    val files: List<KtFile>
    val diagnostics: Map<String, List<Diagnostic>>
}

abstract class KotlinCompilerFacade(val environment: KotlinCoreEnvironment) {
    abstract fun analyze(platformFiles: List<SourceFile>, commonFiles: List<SourceFile>): AnalysisResult

    companion object {
        const val TEST_MODULE_NAME = "test-module"

        fun create(
            disposable: Disposable,
            updateConfiguration: CompilerConfiguration.() -> Unit,
            registerExtensions: Project.(CompilerConfiguration) -> Unit,
        ): KotlinCompilerFacade {
            val configuration = CompilerConfiguration.create().apply {
                put(CommonConfigurationKeys.MODULE_NAME, TEST_MODULE_NAME)
                put(CommonConfigurationKeys.VERIFY_IR, IrVerificationMode.ERROR)
                this.targetPlatform = JvmPlatforms.unspecifiedJvmPlatform
                put(JVMConfigurationKeys.JVM_TARGET, JvmTarget.JVM_11)
                @OptIn(MessageCollectorAccess::class)
                messageCollector = TestMessageCollector
                updateConfiguration()
                put(CommonConfigurationKeys.USE_FIR, languageVersionSettings.languageVersion.usesK2)
                parseTreeKind = PsiParseTreeKind
            }
            @OptIn(CoreEnvironmentDeprecation::class)
            val environment = KotlinCoreEnvironment.create(disposable, configuration)
            ComposePluginRegistrar.checkCompilerConfiguration(configuration)
            environment.project.registerExtensions(configuration)
            return if (configuration.languageVersionSettings.languageVersion.usesK2) {
                K2CompilerFacade(environment)
            } else {
                error("K1 is no longer supported")
            }
        }
    }
}

private object TestMessageCollector : MessageCollector {
    override fun clear() {}

    override fun report(severity: CompilerMessageSeverity, message: String, location: CompilerMessageSourceLocation?) {
        if (severity === CompilerMessageSeverity.ERROR) {
            throw AssertionError(if (location == null) message else "(${location.path}:${location.line}:${location.column}) $message")
        }
    }

    override fun hasErrors(): Boolean = false
}

class FirAnalysisResult(
    val frontendOutput: AllModulesFrontendOutput,
    override val files: List<KtFile>,
    val reporter: BaseDiagnosticsCollector,
) : AnalysisResult {
    override val diagnostics: Map<String, List<AnalysisResult.Diagnostic>>
        get() = reporter.diagnostics.filterIsInstance<KtDiagnosticWithSource>().filter { it.element is KtPsiSourceElement }.groupBy(
            keySelector = { (it.element as KtPsiSourceElement).psi.containingFile.name },
            valueTransform = { AnalysisResult.Diagnostic(it.factoryName, it.textRanges) }
        )
}

class K2CompilerFacade(environment: KotlinCoreEnvironment) : KotlinCompilerFacade(environment) {
    private val project: Project get() = environment.project
    private val configuration: CompilerConfiguration get() = environment.configuration

    private fun createSourceSession(
        moduleData: FirModuleData,
        context: FirJvmSessionFactory.Context,
        librarySession: FirSession,
    ): FirSession = FirJvmSessionFactory.createSourceSession(
        moduleData,
        createIncrementalCompilationSymbolProviders = { null },
        configuration.getCompilerExtensions(FirExtensionRegistrar),
        configuration,
        context,
        kmpModuleKind = KmpModuleKind.SingleModule,
        init = {
            registerComponent(
                FirBuiltinSyntheticFunctionInterfaceProvider::class,
                librarySession.syntheticFunctionInterfacesSymbolProvider
            )
        }
    )

    override fun analyze(platformFiles: List<SourceFile>, commonFiles: List<SourceFile>): FirAnalysisResult {
        val rootModuleName = configuration.get(CommonConfigurationKeys.MODULE_NAME, "main")
        val dependencyList = DependencyListForCliModule.build(Name.identifier(rootModuleName))
        val projectEnvironment = VfsBasedProjectEnvironment(
            project,
            VirtualFileManager.getInstance().getFileSystem(StandardFileSystems.FILE_PROTOCOL),
            environment::createPackagePartProvider
        )
        val context = FirJvmSessionFactory.Context(
            configuration, projectEnvironment, JvmClasspath.ProjectLibraries(), projectEnvironment.javaInterop(configuration),
        )
        val sharedLibrarySession = FirJvmSessionFactory.createSharedLibrarySession(
            Name.identifier(rootModuleName), configuration.getCompilerExtensions(FirExtensionRegistrar),
            configuration.languageVersionSettings, context,
        )
        val librarySession = FirJvmSessionFactory.createLibrarySession(
            sharedLibrarySession, dependencyList.moduleDataProvider, configuration.getCompilerExtensions(FirExtensionRegistrar),
            configuration.languageVersionSettings, context,
        )
        val commonModuleData = FirSourceModuleData(
            Name.identifier("$rootModuleName-common"), dependencyList.regularDependencies,
            dependencyList.dependsOnDependencies, dependencyList.friendDependencies, CommonPlatforms.defaultCommonPlatform,
        )
        val platformModuleData = FirSourceModuleData(
            Name.identifier(rootModuleName), dependencyList.regularDependencies,
            dependencyList.dependsOnDependencies + commonModuleData, dependencyList.friendDependencies, JvmPlatforms.jvm8,
        )
        val commonSession = createSourceSession(commonModuleData, context, librarySession)
        val platformSession = createSourceSession(platformModuleData, context, librarySession)

        val commonKtFiles = commonFiles.map { it.toKtFile(project) }
        val platformKtFiles = platformFiles.map { it.toKtFile(project) }
        val reporter = DiagnosticsCollectorImpl()
        val commonAnalysis = buildResolveAndCheckFirFromKtFiles(commonSession, commonKtFiles, reporter)
        val platformAnalysis = buildResolveAndCheckFirFromKtFiles(platformSession, platformKtFiles, reporter)
        return FirAnalysisResult(
            AllModulesFrontendOutput(listOf(commonAnalysis, platformAnalysis)), commonKtFiles + platformKtFiles, reporter
        )
    }
}
