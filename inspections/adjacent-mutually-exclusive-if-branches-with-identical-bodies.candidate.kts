import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiWhiteSpace
import com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.KaSubtypingErrorTypePolicy
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.*
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*
import org.jetbrains.kotlin.psi.psiUtil.*
import org.jetbrains.kotlin.idea.references.mainReference

data class Guard(val subject: KtNameReferenceExpression, val type: KtTypeReference?, val negated: Boolean)

fun leadingGuard(condition: KtExpression?): Guard? {
    var current = KtPsiUtil.deparenthesize(condition)
    while (current is KtBinaryExpression && current.operationToken == KtTokens.ANDAND) {
        ProgressManager.checkCanceled()
        current = KtPsiUtil.deparenthesize(current.left)
    }
    return when (current) {
        is KtIsExpression -> {
            val subject = KtPsiUtil.deparenthesize(current.leftHandSide) as? KtNameReferenceExpression ?: return null
            Guard(subject, current.typeReference ?: return null, current.isNegated)
        }
        is KtPrefixExpression -> {
            if (current.operationToken != KtTokens.EXCL) return null
            val subject = KtPsiUtil.deparenthesize(current.baseExpression) as? KtNameReferenceExpression ?: return null
            Guard(subject, null, true)
        }
        is KtNameReferenceExpression -> Guard(current, null, false)
        else -> null
    }
}

fun KaSession.classHierarchyKnown(symbol: KaClassSymbol, known: MutableMap<KaClassSymbol, Boolean>): Boolean {
    known[symbol]?.let { return it }
    ProgressManager.checkCanceled()
    known[symbol] = false
    val complete = symbol.superTypes.all { type ->
        val parent = (type as? KaClassType)?.symbol as? KaClassSymbol ?: return@all false
        classHierarchyKnown(parent, known)
    }
    known[symbol] = complete
    return complete
}

fun KaSession.mutuallyExclusive(first: Guard, second: Guard, known: MutableMap<KaClassSymbol, Boolean>): Boolean {
    val subject = first.subject.mainReference.resolveToSymbol() as? KaVariableSymbol ?: return false
    when (subject) {
        is KaValueParameterSymbol -> Unit
        is KaLocalVariableSymbol -> {
            val declaration = subject.psi as? KtProperty ?: return false
            if (declaration.isVar || declaration.hasDelegate()) return false
        }
        else -> return false
    }
    if (subject != second.subject.mainReference.resolveToSymbol()) return false

    if (first.type == null || second.type == null) {
        return first.type == null && second.type == null && first.negated != second.negated && subject.returnType.isBooleanType
    }

    val left = first.type.type as? KaClassType ?: return false
    val right = second.type.type as? KaClassType ?: return false
    if (first.negated != second.negated) return left.semanticallyEquals(right, KaSubtypingErrorTypePolicy.STRICT)
    if (first.negated) return false
    if (left.isMarkedNullable && right.isMarkedNullable) return false
    val leftClass = left.symbol as? KaNamedClassSymbol ?: return false
    val rightClass = right.symbol as? KaNamedClassSymbol ?: return false
    if (leftClass == rightClass) return false
    val leftInterface = leftClass.classKind == KaClassKind.INTERFACE || leftClass.classKind == KaClassKind.ANNOTATION_CLASS
    val rightInterface = rightClass.classKind == KaClassKind.INTERFACE || rightClass.classKind == KaClassKind.ANNOTATION_CLASS
    if (leftInterface && rightInterface) return false
    if (leftInterface && rightClass.modality != KaSymbolModality.FINAL) return false
    if (rightInterface && leftClass.modality != KaSymbolModality.FINAL) return false
    return classHierarchyKnown(leftClass, known) && classHierarchyKnown(rightClass, known) &&
        !leftClass.isSubClassOf(rightClass) && !rightClass.isSubClassOf(leftClass)
}

data class Shape(val token: IElementType, val leafText: String?, val children: List<Int>, val binding: KaSymbol?)

class BodyShapes(private val session: KaSession?) {
    private val shapes = mutableMapOf<Shape, Int>()
    private val byElement = mutableMapOf<PsiElement, Int>()

    fun shapeId(element: PsiElement): Int = byElement[element] ?: computeId(element).also { byElement[element] = it }

    fun bodyId(body: KtExpression): Int {
        val singleton = if (body is KtBlockExpression) body.statements.singleOrNull() else body
        return shapeId(singleton ?: body)
    }

    private fun computeId(element: PsiElement): Int {
        ProgressManager.checkCanceled()
        if (element is PsiErrorElement) return 0
        val children = mutableListOf<Int>()
        var child = element.firstChild
        val leafText = if (child == null) element.text else null
        while (child != null) {
            if (child !is PsiWhiteSpace && child !is PsiComment) {
                val id = shapeId(child)
                if (id == 0) return 0
                children.add(id)
            }
            child = child.nextSibling
        }
        val binding = session?.let {
            with(it) {
                if (element is KtCallExpression) {
                    element.resolveToCall()?.successfulFunctionCallOrNull()?.symbol ?: return 0
                } else if (element is KtNameReferenceExpression || element is KtArrayAccessExpression ||
                    element is KtLabelReferenceExpression || element is KtOperationReferenceExpression &&
                    element.text !in setOf("=", "===", "!==", "&&", "||", "?:", "is", "!is", "as", "as?", "!!")
                ) {
                    (element as KtReferenceExpression).mainReference.resolveToSymbol() ?: return 0
                } else null
            }
        }
        return shapes.getOrPut(Shape(element.node.elementType, leafText, children, binding)) { shapes.size + 1 }
    }
}

data class AdjacentBranches(val firstGuard: Guard, val secondGuard: Guard, val firstBody: KtExpression, val secondBody: KtExpression, val second: KtIfExpression)

val duplicateBranches = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val syntax = BodyShapes(null)
    val candidates = mutableListOf<AdjacentBranches>()

    for (block in file.descendantsOfType<KtBlockExpression>()) {
        ProgressManager.checkCanceled()
        val statements = block.statements
        for (index in 1 until statements.size) {
            ProgressManager.checkCanceled()
            val first = statements[index - 1] as? KtIfExpression ?: continue
            val second = statements[index] as? KtIfExpression ?: continue
            if (first.`else` != null || second.`else` != null) continue
            val firstGuard = leadingGuard(first.condition) ?: continue
            val secondGuard = leadingGuard(second.condition) ?: continue
            if (firstGuard.subject.getReferencedName() != secondGuard.subject.getReferencedName()) continue
            val firstBody = first.then ?: continue
            val secondBody = second.then ?: continue
            val shape = syntax.bodyId(firstBody)
            if (shape == 0 || shape != syntax.bodyId(secondBody)) continue
            candidates.add(AdjacentBranches(firstGuard, secondGuard, firstBody, secondBody, second))
        }
    }

    if (candidates.isEmpty()) return@localInspection
    analyze(file) {
        val hierarchy = mutableMapOf<KaClassSymbol, Boolean>()
        val semantics = BodyShapes(this)
        for ((firstGuard, secondGuard, firstBody, secondBody, second) in candidates) {
            ProgressManager.checkCanceled()
            if (!mutuallyExclusive(firstGuard, secondGuard, hierarchy)) continue
            val shape = semantics.bodyId(firstBody)
            if (shape == 0 || shape != semantics.bodyId(secondBody)) continue
            inspection.registerProblem(second.ifKeyword, "Adjacent mutually exclusive 'if' statements have matching bodies")
        }
    }
}

listOf(
    InspectionKts(
        id = "adjacent-mutually-exclusive-if-branches-with-identical-bodies",
        localTool = duplicateBranches,
        language = "kotlin",
        name = "Adjacent mutually exclusive 'if' statements with matching bodies",
        htmlDescription = """
            <html><body><p>Reports the second of two adjacent standalone <code>if</code> statements with matching
            bodies and resolved references when their leading guards cannot both succeed. The guards must test
            the same parameter or immutable local through incompatible type checks or opposite Boolean values.</p></body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    )
)
