import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtIsExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports paired-value predicates where a runtime type test for one destructured value is used as
    proof of a required property for the other value. Type membership does not establish a more
    specific representation property such as JVM erasure; check that property directly.
    </body>
    </html>
""".trimIndent()

val pairedTypeCheckUsedAsPropertyProof = localInspection { psiFile, inspection ->
    fun destructuringEntryReferencedBy(
        expression: KtExpression,
        entries: List<KtDestructuringDeclarationEntry>,
    ): KtDestructuringDeclarationEntry? {
        val referencedEntries = expression.descendantsOfType<KtNameReferenceExpression>()
            .mapNotNull { it.reference?.resolve() as? KtDestructuringDeclarationEntry }
            .filter { it in entries }
            .distinct()
        return referencedEntries.singleOrNull()
    }

    val destructuringsByFunction = HashMap<KtFunctionLiteral, MutableList<KtDestructuringDeclaration>>()
    psiFile.descendantsOfType<KtDestructuringDeclaration>().forEach { destructuring ->
        val functionLiteral = destructuring.parents(withSelf = false)
            .filterIsInstance<KtFunctionLiteral>()
            .firstOrNull() ?: return@forEach
        destructuringsByFunction.getOrPut(functionLiteral) { ArrayList() }.add(destructuring)
    }

    psiFile.descendantsOfType<KtBinaryExpression>().forEach { binary ->
        if (binary.operationToken != KtTokens.OROR) return@forEach

        val left = binary.left ?: return@forEach
        val right = binary.right ?: return@forEach
        val negated = when {
            left is KtPrefixExpression && left.operationToken == KtTokens.EXCL && right is KtIsExpression -> left to right
            right is KtPrefixExpression && right.operationToken == KtTokens.EXCL && left is KtIsExpression -> right to left
            else -> return@forEach
        }
        val negatedExpression = negated.first.baseExpression ?: return@forEach
        val negatedQualified = negatedExpression as? KtQualifiedExpression ?: return@forEach
        if (negatedQualified.receiverExpression !is KtQualifiedExpression) return@forEach
        val typeCheck = negated.second
        if (typeCheck.isNegated) return@forEach
        if (typeCheck.leftHandSide !is KtQualifiedExpression) return@forEach

        val functionLiteral = binary.parents(withSelf = false)
            .filterIsInstance<KtFunctionLiteral>()
            .firstOrNull() ?: return@forEach
        val hasPairedDestructuring = destructuringsByFunction[functionLiteral]
            .orEmpty()
            .any { destructuring ->
                val entries = destructuring.entries
                if (entries.size != 2) return@any false
                val predicateEntry = destructuringEntryReferencedBy(negatedExpression, entries)
                val typeCheckedEntry = destructuringEntryReferencedBy(typeCheck.leftHandSide, entries)
                predicateEntry != null && typeCheckedEntry != null && predicateEntry != typeCheckedEntry
            }
        if (!hasPairedDestructuring) return@forEach

        inspection.registerProblem(
            typeCheck,
            "A runtime type check on one paired value does not prove the required property of the other; check the property directly",
        )
    }
}

listOf(
    InspectionKts(
        id = "paired-type-check-used-as-property-proof",
        localTool = pairedTypeCheckUsedAsPropertyProof,
        name = "Paired type check used as property proof",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
