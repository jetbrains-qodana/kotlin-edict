package org.jetbrains.kotlin.documentation.analyzer

import org.jetbrains.kotlin.platform.CommonPlatforms
import org.jetbrains.kotlin.test.TestInfrastructureInternals
import org.jetbrains.kotlin.test.builders.LanguageVersionSettingsBuilder
import org.jetbrains.kotlin.test.directives.LanguageSettingsDirectives
import org.jetbrains.kotlin.test.directives.ModuleStructureDirectives
import org.jetbrains.kotlin.test.directives.model.ComposedDirectivesContainer
import org.jetbrains.kotlin.test.directives.model.DirectiveApplicability
import org.jetbrains.kotlin.test.directives.model.RegisteredDirectives
import org.jetbrains.kotlin.test.directives.model.SimpleDirectivesContainer
import org.jetbrains.kotlin.test.directives.model.ValueDirective
import org.jetbrains.kotlin.test.directives.model.singleOrZeroValue
import org.jetbrains.kotlin.test.model.ArtifactKind
import org.jetbrains.kotlin.test.model.BackendKind
import org.jetbrains.kotlin.test.model.DependencyKind
import org.jetbrains.kotlin.test.model.FrontendKind
import org.jetbrains.kotlin.test.services.AssertionsService
import org.jetbrains.kotlin.test.services.DefaultRegisteredDirectivesProvider
import org.jetbrains.kotlin.test.services.DefaultsProvider
import org.jetbrains.kotlin.test.services.JUnit5Assertions
import org.jetbrains.kotlin.test.services.KotlinTestInfo
import org.jetbrains.kotlin.test.services.TestServices
import org.jetbrains.kotlin.test.services.impl.ModuleStructureExtractorImpl
import org.jetbrains.kotlin.test.services.impl.RegisteredDirectivesParser
import java.io.File

@OptIn(TestInfrastructureInternals::class)
internal fun parseTestDataModules(testDataFile: File): List<TestDataModule> {
    val services = TestServices().apply {
        register(AssertionsService::class, JUnit5Assertions)
        register(KotlinTestInfo::class, KotlinTestInfo("KdmAnalyzer", testDataFile.nameWithoutExtension, emptySet()))
        register(
            DefaultsProvider::class,
            DefaultsProvider(
                frontendKind = FrontendKind.NoFrontend,
                backendKind = BackendKind.NoBackend,
                defaultLanguageSettingsBuilder = LanguageVersionSettingsBuilder(),
                targetPlatform = CommonPlatforms.defaultCommonPlatform,
                artifactKind = ArtifactKind.NoArtifact,
                targetBackend = null,
                defaultDependencyKind = DependencyKind.Source,
            ),
        )
        register(DefaultRegisteredDirectivesProvider::class, DefaultRegisteredDirectivesProvider(RegisteredDirectives.Empty))
    }
    val structure = ModuleStructureExtractorImpl(
        services,
        additionalSourceProviders = emptyList(),
        moduleStructureTransformers = emptyList(),
        environmentConfigurators = emptyList(),
    ).splitTestDataByModules(
        testDataFile.canonicalPath,
        ComposedDirectivesContainer(ModuleStructureDirectives, LanguageSettingsDirectives, KdmTestDirectives),
    )
    return structure.modules.map { module ->
        TestDataModule(
            name = module.name,
            platform = module.directives.singleOrZeroValue(KdmTestDirectives.PLATFORM) ?: KdAnalyzerPlatform.JVM,
            dependsOn = module.dependsOnDependencies.mapTo(linkedSetOf()) { it.dependencyModule.name },
            files = module.files.associate { file ->
                val lines = file.originalContent.lines()
                val headerEnd = lines.indexOfLast {
                    RegisteredDirectivesParser.parseDirective(it)?.name in setOf("MODULE", "PLATFORM", "FILE")
                }
                file.relativePath to lines.drop(headerEnd + 1).joinToString("\n")
            },
        )
    }
}

internal data class TestDataModule(
    val name: String,
    val platform: KdAnalyzerPlatform,
    val dependsOn: Set<String>,
    val files: Map<String, String>,
)

private object KdmTestDirectives : SimpleDirectivesContainer() {
    val PLATFORM: ValueDirective<KdAnalyzerPlatform> by enumDirective(
        description = "Platform of the documentation analyzer source set (JVM by default).",
        applicability = DirectiveApplicability.Module,
    )
}
