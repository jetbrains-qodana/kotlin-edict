package org.jetbrains.kotlin.documentation.analyzer

import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.diagnostics.KaSeverity
import org.jetbrains.kotlin.analysis.api.diagnostics.diagnostics
import org.jetbrains.kotlin.analysis.api.scopes.fileScope
import org.jetbrains.kotlin.analysis.api.standalone.fir.test.configurators.StandaloneModeConfigurator
import org.jetbrains.kotlin.analysis.api.symbols.*
import org.jetbrains.kotlin.analysis.test.framework.base.AbstractAnalysisApiBasedTest
import org.jetbrains.kotlin.analysis.test.framework.projectStructure.KtTestModule
import org.jetbrains.kotlin.analysis.test.framework.test.configurators.AnalysisApiTestConfigurator
import org.jetbrains.kotlin.documentation.analyzer.ids.generateDeclarationId
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtTypeParameter
import org.jetbrains.kotlin.psi.psiUtil.parentsWithSelf
import org.jetbrains.kotlin.test.services.TestServices

abstract class AbstractUniqueDeclarationIdGoldenTest : AbstractAnalysisApiBasedTest() {
    override val configurator: AnalysisApiTestConfigurator =
        object : AnalysisApiTestConfigurator by StandaloneModeConfigurator() {
            override val testPrefixes: List<String> = emptyList()
        }

    override fun doTestByMainModuleAndOptionalMainFile(mainFile: KtFile?, mainModule: KtTestModule, testServices: TestServices) {
        val contextFile = mainFile ?: mainModule.ktFiles.firstOrNull() ?: error("The fixture must contain a Kotlin file")
        analyzeForTest(contextFile) {
            val errorsByDeclaration = HashMap<PsiElement, MutableList<String>>()
            for (file in mainModule.psiFiles.filterIsInstance<KtFile>()) {
                for (diagnostic in @OptIn(KaExperimentalApi::class) file.diagnostics()) {
                    if (diagnostic.severity != KaSeverity.ERROR) continue
                    val declaration = owningDeclaration(diagnostic.psi) ?: continue
                    errorsByDeclaration.getOrPut(declaration) { mutableListOf() }.add(diagnostic.factoryName)
                }
            }
            val unhashed = dumpDeclarationIds(mainModule.psiFiles, errorsByDeclaration, hashSignature = false)
            assertEqualsToTestOutputFile(unhashed, ".txt")
            val hashed = dumpDeclarationIds(mainModule.psiFiles, errorsByDeclaration, hashSignature = true)
            assertEqualsToTestOutputFile(hashed, ".hashed.txt")
        }
    }

    private fun owningDeclaration(psi: PsiElement): KtDeclaration? =
        psi.parentsWithSelf.filterIsInstance<KtDeclaration>().firstOrNull { it !is KtParameter && it !is KtTypeParameter }
}

context(session: KaSession)
internal fun dumpDeclarationIds(
    files: Collection<PsiFile>,
    errorsByDeclaration: Map<PsiElement, List<String>> = emptyMap(),
    hashSignature: Boolean,
): String {
    val ids = LinkedHashMap<String, MutableList<PsiElement?>>()
    fun add(symbol: KaSymbol) {
        try {
            val id = generateDeclarationId(symbol, hashSignature = hashSignature)
            ids.getOrPut(id) { mutableListOf() }.add(symbol.realPsi)
        } catch (e: IllegalArgumentException) {
            error("Failed to generate a declaration ID for $symbol: ${e.message}")
        }
    }
    fun KaSymbol.sourceOrderKey(): Int = realPsi?.textOffset ?: Int.MAX_VALUE
    for (file in files) {
        if (file is KtFile) {
            val packageSymbol = if (file.packageFqName.isRoot) rootPackageSymbol else findPackage(file.packageFqName)
            packageSymbol?.let(::add)
            for (symbol in file.symbol.fileScope.declarations.sortedBy(KaSymbol::sourceOrderKey)) {
                add(symbol)
            }
        }
    }
    return ids.entries.joinToString("\n", postfix = "\n") { (id, declarations) ->
        val errors = declarations.filterNotNull().flatMap { errorsByDeclaration[it].orEmpty() }.distinct().sorted()
        if (errors.isEmpty()) id else "$id  // ${errors.joinToString(", ")}"
    }
}
