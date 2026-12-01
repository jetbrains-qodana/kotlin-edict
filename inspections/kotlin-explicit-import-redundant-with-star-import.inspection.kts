import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaIdeApi
import org.jetbrains.kotlin.analysis.api.components.KaScopeKind
import org.jetbrains.kotlin.analysis.api.components.importingScopeContext
import org.jetbrains.kotlin.analysis.api.components.resolveToSymbols
import org.jetbrains.kotlin.analysis.api.scopes.KaScope
import org.jetbrains.kotlin.analysis.api.session.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.api.symbols.markers.KaNamedSymbol
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtSimpleNameExpression

fun KtImportDirective.nameReference(): KtSimpleNameExpression? = when (val expression = importedReference) {
    is KtSimpleNameExpression -> expression
    is KtDotQualifiedExpression -> expression.selectorExpression as? KtSimpleNameExpression
    else -> null
}

fun symbolsByName(scopes: List<KaScope>, names: Set<Name>): Map<Name, Set<KaSymbol>> {
    val result = mutableMapOf<Name, MutableSet<KaSymbol>>()
    for (scope in scopes) {
        ProgressManager.checkCanceled()
        val symbols = scope.classifiers(names) + scope.callables(names)
        for (symbol in symbols) {
            ProgressManager.checkCanceled()
            val name = (symbol as? KaNamedSymbol)?.name ?: continue
            result.getOrPut(name) { mutableSetOf() }.add(symbol)
        }
    }
    return result
}

@OptIn(KaIdeApi::class)
val redundantImport = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    if (file.isScript()) return@localInspection
    val imports = file.importDirectives
    if (imports.any { !it.isValidImport || it.importPath == null }) return@localInspection

    val stars = imports.filter { it.isAllUnder }
    if (stars.isEmpty()) return@localInspection

    val explicit = imports.filterNot { it.isAllUnder }.groupBy { it.importPath?.importedName }
    val candidates = explicit.mapNotNull { (name, directives) ->
        val directive = directives.singleOrNull() ?: return@mapNotNull null
        if (name == null || directive.alias != null) return@mapNotNull null
        name to directive
    }.toMap()
    if (candidates.isEmpty()) return@localInspection

    analyze(file) {
        for (star in stars) {
            ProgressManager.checkCanceled()
            if (star.nameReference()?.mainReference?.resolveToSymbols()?.size != 1) return@analyze
        }

        val scopes = file.importingScopeContext.scopes
        val starScopes = scopes.filter { it.kind is KaScopeKind.ExplicitStarImportingScope }.map { it.scope }
        val starSymbols = symbolsByName(starScopes, candidates.keys)
        if (starSymbols.isEmpty()) return@analyze

        val competingScopes = scopes.filter {
            it.kind is KaScopeKind.PackageMemberScope || it.kind is KaScopeKind.DefaultSimpleImportingScope
        }.map { it.scope }
        val competingSymbols = symbolsByName(competingScopes, starSymbols.keys)

        for ((name, availableSymbols) in starSymbols) {
            ProgressManager.checkCanceled()
            val directive = candidates.getValue(name)
            val targets = directive.nameReference()?.mainReference?.resolveToSymbols()?.toSet().orEmpty()
            if (availableSymbols != targets) continue
            if (competingSymbols[name].orEmpty().any { it !in targets }) continue
            inspection.registerProblem(directive, "Explicit import is redundant with the existing star import")
        }
    }
}

listOf(
    InspectionKts(
        id = "kotlin-explicit-import-redundant-with-star-import",
        language = "kotlin",
        localTool = redundantImport,
        name = "Explicit import redundant with a star import",
        htmlDescription = """
            <html><body>
            Reports an unaliased explicit import when an existing star import makes the same declarations
            available without a competing declaration from another explicit import, the file's package,
            or a default single-name import. Aliases and script imports are left alone.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
