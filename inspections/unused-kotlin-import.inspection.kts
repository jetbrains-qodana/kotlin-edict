import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiPackage
import com.intellij.psi.PsiRecursiveElementWalkingVisitor
import org.jetbrains.kotlin.analysis.api.KaIdeApi
import org.jetbrains.kotlin.analysis.api.components.resolveToSymbols
import org.jetbrains.kotlin.analysis.api.session.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaClassKind
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaTypeAliasSymbol
import org.jetbrains.kotlin.analysis.api.symbols.containingDeclaration
import org.jetbrains.kotlin.analysis.api.symbols.importableFqName
import org.jetbrains.kotlin.analysis.api.symbols.isSubClassOf
import org.jetbrains.kotlin.analysis.api.symbols.markers.KaNamedSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.idea.references.KtReference
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.kdoc.parser.KDocKnownTag
import org.jetbrains.kotlin.kdoc.psi.impl.KDocLink
import org.jetbrains.kotlin.kdoc.psi.impl.KDocName
import org.jetbrains.kotlin.kdoc.psi.impl.KDocTag
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.*

fun KtImportDirective.importReference(): KtReference? {
    val reference = importedReference
    val selector = if (reference is KtQualifiedExpression) reference.selectorExpression else reference
    return (selector as? KtSimpleNameExpression)?.mainReference
}

fun KtReference.hasResolvedImportTarget(): Boolean = multiResolve(false).any { result ->
    val target = result.element
    result.isValidResult && target != null && target !is PsiPackage
}

fun KtSimpleNameExpression.hasExplicitReceiver(): Boolean {
    val enclosing = parent
    if (enclosing is KtCallableReferenceExpression) {
        return enclosing.callableReference == this && enclosing.receiverExpression != null
    }
    val selector = if (enclosing is KtCallExpression && enclosing.calleeExpression == this) enclosing else this
    return (selector.parent as? KtQualifiedExpression)?.selectorExpression == selector
}

@OptIn(KaIdeApi::class)
fun unusedExplicitImports(file: KtFile): List<KtImportDirective> {
    val remaining = mutableMapOf<Name, MutableMap<FqName, MutableList<KtImportDirective>>>()
    for (directive in file.importDirectives) {
        ProgressManager.checkCanceled()
        if (!directive.isValidImport || directive.isAllUnder) continue
        val path = directive.importedFqName?.takeUnless { it.isRoot } ?: continue
        val name = directive.aliasName?.let(Name::identifier) ?: path.shortName()
        remaining.getOrPut(name, ::mutableMapOf).getOrPut(path, ::mutableListOf).add(directive)
    }
    if (remaining.isEmpty()) return emptyList()

    var malformed = false
    return analyze(file) {
        val localKDocSubjects = mutableSetOf<KDocLink>()
        val unresolvedKDocSelectors = mutableSetOf<Name>()
        val ambiguousKDocQualifiers = mutableSetOf<Name>()
        val importedClasses = mutableMapOf<KtImportDirective, List<KaClassSymbol>>()

        fun protectTarget(name: Name, path: FqName) {
            val imports = remaining[name] ?: return
            imports.remove(path)
            if (imports.isEmpty()) remaining.remove(name)
        }

        fun checkConvention(reference: KtReference, names: Collection<Name>) {
            val relevantNames = names.filter { it in remaining }
            if (relevantNames.isEmpty()) return
            val symbols = reference.resolveToSymbols()
            val byName = symbols.filterIsInstance<KaNamedSymbol>().groupBy { it.name }
            for (name in relevantNames) {
                val targets = byName[name]
                if (targets.isNullOrEmpty()) {
                    remaining.remove(name)
                    continue
                }
                for (target in targets) {
                    if (target !is KaCallableSymbol || target.isExtension) {
                        val path = target.importableFqName
                        if (path == null) remaining.remove(name) else protectTarget(name, path)
                    }
                }
            }
        }

        fun protectCompanionQualifier(name: Name, companion: KaNamedClassSymbol) {
            if (companion.classKind != KaClassKind.COMPANION_OBJECT || companion.name == name) return
            val owner = companion.containingDeclaration as? KaNamedClassSymbol ?: return
            owner.importableFqName?.let { protectTarget(name, it) }
        }

        fun protectInheritedKDocQualifier(name: Name, declaringClasses: List<KaClassSymbol>) {
            if (declaringClasses.isEmpty()) return
            val paths = remaining[name] ?: return
            val (path, directives) = paths.entries.singleOrNull() ?: run {
                ambiguousKDocQualifiers.add(name)
                return
            }
            val directive = directives.first()
            val classes = importedClasses.getOrPut(directive) {
                directive.importReference()?.resolveToSymbols().orEmpty().mapNotNull { symbol ->
                    when (symbol) {
                        is KaClassSymbol -> symbol
                        is KaTypeAliasSymbol -> (symbol.expandedType as? KaClassType)?.symbol as? KaClassSymbol
                        else -> null
                    }
                }
            }
            if (classes.any { imported -> declaringClasses.any { imported == it || imported.isSubClassOf(it) } }) {
                protectTarget(name, path)
            }
        }

        fun checkKDocName(element: KDocName) {
            val spelling = element.lastChild?.text ?: return
            val name = Name.identifier(KtPsiUtil.unquoteIdentifier(spelling))
            val pathCount = remaining[name]?.size ?: return
            val isSelector = element.getQualifier() != null
            val targets = element.references.filterIsInstance<KtReference>().flatMap { it.resolveToSymbols() }
            if (targets.isEmpty()) {
                if (isSelector) unresolvedKDocSelectors.add(name) else remaining.remove(name)
                return
            }
            for (target in targets) {
                if (isSelector && (target !is KaCallableSymbol || !target.isExtension)) continue
                target.importableFqName?.let { protectTarget(name, it) }
                if (target is KaNamedClassSymbol) protectCompanionQualifier(name, target)
            }
            if (!isSelector && element.parent is KDocName && remaining[name]?.size == pathCount) {
                protectInheritedKDocQualifier(name, targets.filterIsInstance<KaClassSymbol>())
            }
        }

        fun checkName(expression: KtSimpleNameExpression) {
            val name = expression.getReferencedNameAsName()
            if (name !in remaining) return
            val type = expression.parent as? KtUserType
            if (type?.qualifier != null && type.referenceExpression == expression) return
            val hasReceiver = expression.hasExplicitReceiver()
            val isCallee = (expression.parent as? KtCallExpression)?.calleeExpression == expression
            val targets = expression.mainReference.resolveToSymbols()
            if (targets.isEmpty()) remaining.remove(name)
            for (target in targets) {
                if (hasReceiver && (target !is KaCallableSymbol || !target.isExtension)) continue
                target.importableFqName?.let { protectTarget(name, it) }
                if (!hasReceiver && target is KaNamedClassSymbol) protectCompanionQualifier(name, target)
                if (!hasReceiver && target is KaConstructorSymbol) remaining.remove(name)
                if (!hasReceiver && isCallee && target is KaCallableSymbol &&
                    (target as? KaNamedSymbol)?.name?.asString() == "invoke"
                ) {
                    val companion = target.containingDeclaration as? KaNamedClassSymbol ?: continue
                    protectCompanionQualifier(name, companion)
                }
            }
        }

        file.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: PsiElement) {
                if (remaining.isEmpty() || malformed || element is KtImportList || element is KtPackageDirective) return
                ProgressManager.checkCanceled()
                when (element) {
                    is PsiErrorElement -> malformed = true
                    is KDocTag -> {
                        val tag = element.knownTag
                        if (tag == KDocKnownTag.PARAM || tag == KDocKnownTag.PROPERTY) {
                            element.getSubjectLink()?.let(localKDocSubjects::add)
                        }
                    }
                    is KDocLink -> if (element in localKDocSubjects) return
                    is KDocName -> checkKDocName(element)
                    is KtOperationReferenceExpression -> {
                        if (element.getReferencedNameElementType() == KtTokens.EQ) remaining.remove(Name.identifier("assign"))
                        for (reference in element.references.filterIsInstance<KtReference>()) {
                            checkConvention(reference, reference.resolvesByNames)
                        }
                    }
                    is KtSimpleNameExpression -> checkName(element)
                    is KtDestructuringDeclaration -> {
                        element.entries.forEachIndexed { index, entry ->
                            if (entry.name == "_") return@forEachIndexed
                            val name = Name.identifier("component${index + 1}")
                            if (name !in remaining) return@forEachIndexed
                            val references = entry.references.filterIsInstance<KtReference>()
                            if (references.isEmpty()) remaining.remove(name)
                            for (reference in references) checkConvention(reference, setOf(name))
                        }
                    }
                    is KtPropertyDelegate -> {
                        val isReadOnly = (element.parent as? KtProperty)?.isVar == false
                        for (reference in element.references.filterIsInstance<KtReference>()) {
                            val names = reference.resolvesByNames.filterNot { isReadOnly && it.asString() == "setValue" }
                            checkConvention(reference, names)
                        }
                    }
                    is KtCallExpression, is KtArrayAccessExpression, is KtForExpression, is KtCollectionLiteralExpression -> {
                        for (reference in element.references.filterIsInstance<KtReference>()) {
                            checkConvention(reference, reference.resolvesByNames)
                        }
                    }
                }
                super.visitElement(element)
            }
        })

        if (malformed) return@analyze emptyList()
        remaining.flatMap { (name, imports) ->
            imports.values.flatten().filter { directive ->
                ProgressManager.checkCanceled()
                val reference = directive.importReference() ?: return@filter false
                if (name in unresolvedKDocSelectors || name in ambiguousKDocQualifiers) {
                    val targets = reference.resolveToSymbols()
                    if (targets.isEmpty()) return@filter false
                    if (name in unresolvedKDocSelectors && targets.any { it is KaCallableSymbol && it.isExtension }) {
                        return@filter false
                    }
                    if (name in ambiguousKDocQualifiers && targets.any { it is KaClassSymbol || it is KaTypeAliasSymbol }) {
                        return@filter false
                    }
                }
                reference.hasResolvedImportTarget()
            }
        }
    }
}

val unusedKotlinImport = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    unusedExplicitImports(file).forEach { directive ->
        inspection.registerProblem(directive, "Unused explicit import")
    }
}

listOf(
    InspectionKts(
        id = "unused-kotlin-import",
        localTool = unusedKotlinImport,
        name = "Unused explicit Kotlin import",
        htmlDescription = """
            <html><body>Reports resolved explicit Kotlin imports with no detected use in the same file.
            The inspection checks ordinary references, implicit convention calls, and KDoc names,
            and does not report an import when a potential use cannot be resolved.</body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    ),
)
