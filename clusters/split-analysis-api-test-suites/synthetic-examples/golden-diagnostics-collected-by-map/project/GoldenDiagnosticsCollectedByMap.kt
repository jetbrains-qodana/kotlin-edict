package org.jetbrains.kotlin.documentation.analyzer

import com.intellij.psi.PsiFile
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.diagnostics.diagnostics
import org.jetbrains.kotlin.analysis.test.framework.base.AbstractAnalysisApiBasedTest
import org.jetbrains.kotlin.analysis.test.framework.projectStructure.KtTestModule
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.test.services.TestServices

abstract class AbstractPlainFixtureNamesGoldenTest : AbstractAnalysisApiBasedTest() {
    override fun doTestByMainModuleAndOptionalMainFile(
        mainFile: KtFile?,
        mainModule: KtTestModule,
        testServices: TestServices,
    ) {
        val file = mainFile ?: error("Expected a Kotlin fixture")
        val actual = analyzeForTest(file) {
            renderFixtureNames(mainModule.psiFiles)
        }
        assertEqualsToTestOutputFile(actual, ".txt")
    }
}

@OptIn(KaExperimentalApi::class)
abstract class AbstractErrorFixtureNamesGoldenTest : AbstractAnalysisApiBasedTest() {
    override fun doTestByMainModuleAndOptionalMainFile(
        mainFile: KtFile?,
        mainModule: KtTestModule,
        testServices: TestServices,
    ) {
        val file = mainFile ?: error("Expected a Kotlin fixture")
        val actual = analyzeForTest(file) {
            val names = file.diagnostics().map { it.factoryName }
            renderFixtureNames(mainModule.psiFiles, names)
        }
        assertEqualsToTestOutputFile(actual, ".txt")
    }
}

context(session: KaSession)
private fun renderFixtureNames(files: Collection<PsiFile>, diagnosticNames: List<String> = emptyList()): String =
    (files.map { it.name } + diagnosticNames).joinToString("\n")
