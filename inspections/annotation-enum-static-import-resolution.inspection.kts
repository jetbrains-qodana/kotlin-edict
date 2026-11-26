import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtContinueExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtFunction
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtLoopExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtTreeVisitorVoid

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports static-star member lookup iterations that exit when primary owner or class-adapter
    resolution fails. The imported owner may still denote a JVM facade or externally resolved
    container, so the iteration must preserve the owner for its independent fallback lookup.
    </body>
    </html>
""".trimIndent()

fun String.normalizedIdentifier(): String = lowercase().filter(Char::isLetterOrDigit)

fun String.identifiesStaticStarImports(): Boolean {
    val normalized = normalizedIdentifier()
    return "static" in normalized && "star" in normalized && "import" in normalized
}

fun String.identifiesOwnerResolution(): Boolean {
    val normalized = normalizedIdentifier()
    return "class" in normalized || "adapter" in normalized ||
        "owner" in normalized || "container" in normalized
}

fun String.identifiesMemberLookup(): Boolean {
    val normalized = normalizedIdentifier()
    return "member" in normalized || "field" in normalized || "external" in normalized
}

fun KtExpression.immediateSelectorName(): String? = when (this) {
    is KtNameReferenceExpression -> getReferencedName()
    is KtCallExpression -> (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
    is KtDotQualifiedExpression -> selectorExpression?.immediateSelectorName()
    else -> null
}

fun KtExpression.identifiesStaticStarRange(): Boolean =
    immediateSelectorName()?.identifiesStaticStarImports() == true

fun KtExpression.identifiesOwnerResolutionExpression(): Boolean = when (this) {
    is KtNameReferenceExpression -> getReferencedName().identifiesOwnerResolution()
    is KtCallExpression ->
        (calleeExpression as? KtNameReferenceExpression)
            ?.getReferencedName()
            ?.identifiesOwnerResolution() == true
    is KtDotQualifiedExpression -> selectorExpression?.identifiesOwnerResolutionExpression() == true
    else -> false
}

sealed class StaticStarIteration(val memberLookupGenerationAtStart: Int) {
    val exits: MutableList<PsiElement> = mutableListOf()

    class Loop(val expression: KtForExpression, memberLookupGenerationAtStart: Int) :
        StaticStarIteration(memberLookupGenerationAtStart)

    class ForEach(val lambda: KtLambdaExpression, memberLookupGenerationAtStart: Int) :
        StaticStarIteration(memberLookupGenerationAtStart)
}

fun directExit(expression: KtExpression?): PsiElement? = when (expression) {
    is KtContinueExpression, is KtReturnExpression -> expression
    is KtBlockExpression -> expression.statements.singleOrNull()?.let(::directExit)
    else -> null
}

fun KtForExpression.explicitLabelName(): String? =
    (parent as? KtLabeledExpression)
        ?.takeIf { it.baseExpression === this }
        ?.getLabelName()

fun exitTargetsIteration(exit: PsiElement, iteration: StaticStarIteration): Boolean = when (iteration) {
    is StaticStarIteration.Loop -> when (exit) {
        is KtContinueExpression -> {
            val labelName = exit.getLabelName()
            if (labelName == null) {
                PsiTreeUtil.getParentOfType(exit, KtLoopExpression::class.java, true) === iteration.expression
            } else {
                labelName == iteration.expression.explicitLabelName()
            }
        }
        is KtReturnExpression ->
            exit.getLabelName() == null &&
                PsiTreeUtil.getParentOfType(exit, KtFunction::class.java, true) ===
                PsiTreeUtil.getParentOfType(iteration.expression, KtFunction::class.java, true)
        else -> false
    }
    is StaticStarIteration.ForEach ->
        exit is KtReturnExpression &&
            exit.getLabelName() == "forEach" &&
            PsiTreeUtil.getParentOfType(exit, KtLambdaExpression::class.java, true) === iteration.lambda
}

fun nullableGuardedName(condition: KtExpression?): KtExpression? {
    val comparison = condition as? KtBinaryExpression ?: return null
    if (comparison.operationReference.text != "==") return null
    val left = comparison.left ?: return null
    val right = comparison.right ?: return null
    return when {
        left is KtConstantExpression && left.firstChild?.node?.elementType == KtTokens.NULL_KEYWORD -> right
        right is KtConstantExpression && right.firstChild?.node?.elementType == KtTokens.NULL_KEYWORD -> left
        else -> null
    }
}

val staticStarImportFallbackInspection = localInspection { psiFile, inspection ->
    val iterations = ArrayDeque<StaticStarIteration>()
    var memberLookupGeneration = 0

    fun finishIteration(iteration: StaticStarIteration) {
        if (memberLookupGeneration == iteration.memberLookupGenerationAtStart) return
        iteration.exits.distinct().forEach { exit ->
            inspection.registerProblem(
                exit,
                "Preserve this static-star import owner for external or JVM-facade member fallback",
            )
        }
    }

    psiFile.accept(object : KtTreeVisitorVoid() {
        override fun visitForExpression(expression: KtForExpression) {
            val iteration = expression.loopRange
                ?.takeIf(KtExpression::identifiesStaticStarRange)
                ?.let { StaticStarIteration.Loop(expression, memberLookupGeneration) }
            if (iteration != null) iterations.addLast(iteration)
            super.visitForExpression(expression)
            if (iteration != null) {
                iterations.removeLast()
                finishIteration(iteration)
            }
        }

        override fun visitCallExpression(expression: KtCallExpression) {
            val calleeName = (expression.calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
            if (calleeName?.identifiesMemberLookup() == true) {
                memberLookupGeneration++
            }

            val qualified = expression.parent as? KtDotQualifiedExpression
            val lambda = expression.lambdaArguments.singleOrNull()?.getLambdaExpression()
            val iteration = if (
                calleeName == "forEach" &&
                qualified?.selectorExpression === expression &&
                qualified.receiverExpression.identifiesStaticStarRange() &&
                lambda != null
            ) {
                StaticStarIteration.ForEach(lambda, memberLookupGeneration)
            } else {
                null
            }
            if (iteration != null) iterations.addLast(iteration)
            super.visitCallExpression(expression)
            if (iteration != null) {
                iterations.removeLast()
                finishIteration(iteration)
            }
        }

        override fun visitBinaryExpression(expression: KtBinaryExpression) {
            if (expression.operationReference.text == "?:" &&
                expression.left?.identifiesOwnerResolutionExpression() == true
            ) {
                val exit = directExit(expression.right)
                val iteration = iterations.lastOrNull()
                if (exit != null && iteration != null && exitTargetsIteration(exit, iteration)) {
                    iteration.exits += exit
                }
            }
            super.visitBinaryExpression(expression)
        }

        override fun visitIfExpression(expression: KtIfExpression) {
            if (nullableGuardedName(expression.condition)?.identifiesOwnerResolutionExpression() == true) {
                val exit = directExit(expression.then)
                val iteration = iterations.lastOrNull()
                if (exit != null && iteration != null && exitTargetsIteration(exit, iteration)) {
                    iteration.exits += exit
                }
            }
            super.visitIfExpression(expression)
        }
    })
}

listOf(
    InspectionKts(
        id = "annotation-enum-static-import-resolution",
        localTool = staticStarImportFallbackInspection,
        name = "Static-star member lookup preserves external fallback",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    ),
)
