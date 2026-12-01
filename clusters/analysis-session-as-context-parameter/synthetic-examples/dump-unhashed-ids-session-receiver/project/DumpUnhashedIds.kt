@file:OptIn(org.jetbrains.kotlin.analysis.api.KaExperimentalApi::class)

package org.jetbrains.kotlin.documentation.analyzer

import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.session.useSiteSession
import org.jetbrains.kotlin.analysis.api.standalone.fir.test.configurators.StandaloneModeConfigurator
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.test.framework.base.AbstractAnalysisApiBasedTest
import org.jetbrains.kotlin.analysis.test.framework.projectStructure.KtTestModule
import org.jetbrains.kotlin.analysis.test.framework.test.configurators.AnalysisApiTestConfigurator
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.test.services.TestServices

abstract class AbstractUniqueDeclarationIdGoldenTest : AbstractAnalysisApiBasedTest() {
    override val configurator: AnalysisApiTestConfigurator =
        object : AnalysisApiTestConfigurator by StandaloneModeConfigurator() {
            override val testPrefixes: List<String> = emptyList()
        }

    override fun doTestByMainModuleAndOptionalMainFile(mainFile: KtFile?, mainModule: KtTestModule, testServices: TestServices) {
        val contextFile = mainFile ?: mainModule.ktFiles.firstOrNull() ?: error("The fixture must contain a Kotlin file")
        val actual = analyzeForTest(contextFile) {
            with(useSiteSession) { dumpUnhashedIds(mainModule.psiFiles) }
        }
        assertEqualsToTestOutputFile(actual, ".txt")
    }
}

private fun KaSession.dumpUnhashedIds(files: Collection<PsiFile>): String {
    val ids = LinkedHashMap<String, MutableList<PsiElement?>>()
    fun add(symbol: KaSymbol) {
        try {
            generateDeclarationId(symbol, hashSignature = false)?.let { id ->
                ids.getOrPut(id) { mutableListOf() }.add(symbol.realPsi)
            }
        } catch (_: IllegalArgumentException) {
        }
    }
    for (file in files) {
        if (file is KtFile) {
            val packageSymbol = if (file.packageFqName.isRoot) rootPackageSymbol else findPackage(file.packageFqName)
            packageSymbol?.let(::add)
            file.declarations.forEach { add(it.symbol) }
        }
    }
    return ids.keys.joinToString("\n", postfix = "\n")
}

context(session: KaSession)
private fun generateDeclarationId(symbol: KaSymbol, typeAliasClassId: ClassId? = null, hashSignature: Boolean = true): String? = TODO()
