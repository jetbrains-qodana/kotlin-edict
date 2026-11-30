import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.KaSuccessCallInfo
import org.jetbrains.kotlin.analysis.api.resolution.KaVariableAccessCall
import org.jetbrains.kotlin.analysis.api.resolution.successfulConstructorCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.psi.*

val incrementalPackage = "org.jetbrains.kotlin.incremental"
val sharedCacheType = "$incrementalPackage.IncrementalKlibCache"
val sharedManagerType = "$incrementalPackage.IncrementalKlibCachesManager"
val managerTypes = setOf(sharedManagerType, "$incrementalPackage.IncrementalCachesManager")
val sharedCacheOwners = setOf(sharedManagerType, "$incrementalPackage.IncrementalKlibCompilerRunner", sharedCacheType)
val receiverReturningScopeFunctions = setOf("apply", "also")
val identifierWords = Regex("[A-Z]+(?=[A-Z][a-z]|[^A-Za-z]|$)|[A-Z]?[a-z]+")

fun String.hasJavaScriptQualifier(): Boolean {
    val words = identifierWords.findAll(this).map { it.value.lowercase() }.toList()
    return words.any { it == "js" || it == "javascript" } ||
        words.zipWithNext().any { (first, second) -> first == "java" && second == "script" }
}

fun KtExpression.directReference(): KtNameReferenceExpression? = when (val expression = KtPsiUtil.safeDeparenthesize(this)) {
    is KtNameReferenceExpression -> expression
    is KtDotQualifiedExpression -> expression.selectorExpression as? KtNameReferenceExpression
    else -> null
}

fun KaSession.isDirectSharedCacheValue(initializer: KtExpression, selector: KtExpression): Boolean {
    if (initializer.expressionType?.expandedSymbol?.getFQN() != sharedCacheType) return false
    if (selector is KtCallExpression) {
        val callInfo = selector.resolveToCall()
        val constructor = callInfo?.successfulConstructorCallOrNull()
        if (constructor != null) {
            return constructor.signature.symbol.returnType.expandedSymbol?.getFQN() == sharedCacheType
        }

        val scopeName = (selector.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() ?: return false
        if (scopeName !in receiverReturningScopeFunctions) return false
        val wrapper = KtPsiUtil.safeDeparenthesize(initializer) as? KtDotQualifiedExpression ?: return false
        val receiverCall = wrapper.receiverExpression.cacheValueSelector() as? KtCallExpression ?: return false
        val function = callInfo?.successfulFunctionCallOrNull() ?: return false
        if (function.signature.symbol.callableId?.asSingleFqName()?.asString() != "kotlin.$scopeName") return false
        return receiverCall.resolveToCall()?.successfulConstructorCallOrNull()
            ?.signature?.symbol?.returnType?.expandedSymbol?.getFQN() == sharedCacheType
    }
    val reference = selector as? KtNameReferenceExpression ?: return false
    val access = (reference.resolveToCall() as? KaSuccessCallInfo)?.call as? KaVariableAccessCall ?: return false
    return access.extensionReceiver == null && access.dispatchReceiver?.type?.expandedSymbol?.getFQN() in managerTypes
}

fun KtExpression.cacheValueSelector(): KtExpression? {
    val expression = KtPsiUtil.safeDeparenthesize(this)
    return when (val selector = (expression as? KtQualifiedExpression)?.selectorExpression ?: expression) {
        is KtCallExpression -> selector
        is KtNameReferenceExpression -> selector.takeUnless { it.getReferencedName().hasJavaScriptQualifier() }
        else -> null
    }
}

val sharedCacheNaming = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    if (file.packageFqName.asString() != incrementalPackage) return@localInspection
    val reported = mutableSetOf<KtNamedDeclaration>()
    val candidates = mutableSetOf<KtNamedDeclaration>()

    fun report(declaration: KtNamedDeclaration, message: String) {
        val identifier = declaration.nameIdentifier ?: return
        if (reported.add(declaration)) inspection.registerProblem(identifier, message)
    }

    file.accept(object : KtTreeVisitorVoid() {
        private var inSharedOwner = false

        override fun visitClassOrObject(classOrObject: KtClassOrObject) {
            val previous = inSharedOwner
            inSharedOwner = classOrObject.fqName?.asString() in sharedCacheOwners
            try {
                super.visitClassOrObject(classOrObject)
            } finally {
                inSharedOwner = previous
            }
        }

        override fun visitProperty(property: KtProperty) {
            ProgressManager.checkCanceled()
            if (inSharedOwner && property.name?.hasJavaScriptQualifier() == true) {
                val initializer = property.initializer
                if (initializer != null) {
                    candidates.add(property)
                    val selector = initializer.cacheValueSelector()
                    if (selector != null && analyze(initializer) { isDirectSharedCacheValue(initializer, selector) }) {
                        report(property, "Use a platform-neutral name for this shared Klib cache.")
                    }
                }
            }
            super.visitProperty(property)
        }

        override fun visitParameter(parameter: KtParameter) {
            ProgressManager.checkCanceled()
            if (inSharedOwner && parameter.hasValOrVar() && parameter.parent.parent is KtPrimaryConstructor &&
                parameter.name?.hasJavaScriptQualifier() == true
            ) {
                candidates.add(parameter)
            }
            super.visitParameter(parameter)
        }
    })

    if (candidates.isEmpty()) return@localInspection
    file.accept(object : KtTreeVisitorVoid() {
        override fun visitCallExpression(call: KtCallExpression) {
            ProgressManager.checkCanceled()
            val arguments = call.valueArguments.mapNotNull { argument ->
                val expression = argument.getArgumentExpression() ?: return@mapNotNull null
                val reference = expression.directReference() ?: return@mapNotNull null
                if (!reference.getReferencedName().hasJavaScriptQualifier()) return@mapNotNull null
                expression to reference
            }
            if (arguments.isNotEmpty()) {
                val cachePaths = analyze(call) {
                    val constructor = call.resolveToCall()?.successfulConstructorCallOrNull() ?: return@analyze emptyList()
                    if (constructor.signature.symbol.returnType.expandedSymbol?.getFQN() != sharedCacheType) return@analyze emptyList()
                    arguments.mapNotNull { (expression, reference) ->
                        val parameter = constructor.valueArgumentMapping[expression] ?: constructor.valueArgumentMapping[reference]
                        if (parameter?.returnType?.expandedSymbol?.getFQN() != "java.io.File") return@mapNotNull null
                        val declaration = reference.mainReference.resolveToSymbol()?.psi as? KtNamedDeclaration ?: return@mapNotNull null
                        declaration.takeIf { it in candidates }
                    }
                }
                for (declaration in cachePaths) {
                    report(declaration, "Use a platform-neutral name for this path passed to the shared Klib cache.")
                }
            }
            super.visitCallExpression(call)
        }
    })
}

listOf(
    InspectionKts(
        id = "js-specific-name-for-shared-klib-cache",
        language = "kotlin",
        localTool = sharedCacheNaming,
        name = "JavaScript-specific name for a shared Klib cache",
        htmlDescription = """
            <html><body>
            Reports JavaScript-qualified names in the shared incremental Klib cache, manager, and runner.
            The inspection checks variables initialized directly from the shared cache API, and variables
            passed directly as paths to the shared cache constructor. Use platform-neutral names in shared
            code so that these caches and paths do not appear exclusive to JavaScript.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
