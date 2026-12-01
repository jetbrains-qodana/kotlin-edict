package org.jetbrains.kotlin.documentation.analyzer

import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.diagnostics.KaSeverity
import org.jetbrains.kotlin.analysis.api.diagnostics.diagnostics
import org.jetbrains.kotlin.analysis.api.standalone.fir.test.configurators.StandaloneModeConfigurator
import org.jetbrains.kotlin.analysis.test.framework.base.AbstractAnalysisApiBasedTest
import org.jetbrains.kotlin.analysis.test.framework.projectStructure.KtTestModule
import org.jetbrains.kotlin.analysis.test.framework.test.configurators.AnalysisApiTestConfigurator
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtTypeParameter
import org.jetbrains.kotlin.psi.psiUtil.parentsWithSelf
import org.jetbrains.kotlin.test.services.TestServices

abstract class AbstractDeclarationIdErrorsGoldenTest : AbstractAnalysisApiBasedTest() {
    override val configurator: AnalysisApiTestConfigurator =
        object : AnalysisApiTestConfigurator by StandaloneModeConfigurator() {
            override val testPrefixes: List<String> = emptyList()
        }

    override fun doTestByMainModuleAndOptionalMainFile(
        mainFile: KtFile?,
        mainModule: KtTestModule,
        testServices: TestServices,
    ) {
        val contextFile = mainFile ?: mainModule.ktFiles.firstOrNull() ?: error("The fixture must contain a Kotlin file")
        val actual = analyzeForTest(contextFile) {
            val errorsByDeclaration = HashMap<PsiElement, MutableList<String>>()
            for (file in mainModule.psiFiles.filterIsInstance<KtFile>()) {
                for (diagnostic in @OptIn(KaExperimentalApi::class) file.diagnostics()) {
                    if (diagnostic.severity != KaSeverity.ERROR) continue
                    val declaration = owningDeclaration(diagnostic.psi) ?: continue
                    errorsByDeclaration.getOrPut(declaration) { mutableListOf() }.add(diagnostic.factoryName)
                }
            }
            dumpUnhashedIds(mainModule.psiFiles, errorsByDeclaration)
        }
        assertEqualsToTestOutputFile(actual, ".txt")
    }

    private fun owningDeclaration(psi: PsiElement): KtDeclaration? =
        psi.parentsWithSelf
            .filterIsInstance<KtDeclaration>()
            .firstOrNull { it !is KtParameter && it !is KtTypeParameter }
}

abstract class AbstractUniqueDeclarationIdGoldenTest : AbstractAnalysisApiBasedTest() {
    override val configurator: AnalysisApiTestConfigurator =
        object : AnalysisApiTestConfigurator by StandaloneModeConfigurator() {
            override val testPrefixes: List<String> = emptyList()
        }

    override fun doTestByMainModuleAndOptionalMainFile(
        mainFile: KtFile?,
        mainModule: KtTestModule,
        testServices: TestServices,
    ) {
        val contextFile = mainFile ?: mainModule.ktFiles.firstOrNull() ?: error("The fixture must contain a Kotlin file")
        val actual = analyzeForTest(contextFile) {
            dumpUnhashedIds(mainModule.psiFiles)
        }
        assertEqualsToTestOutputFile(actual, ".txt")
    }
}

context(session: KaSession)
internal fun dumpUnhashedIds(
    files: Collection<PsiFile>,
    errorsByDeclaration: Map<PsiElement, List<String>> = emptyMap(),
): String = dumpDeclarationIds(files, errorsByDeclaration, hashSignature = false)
