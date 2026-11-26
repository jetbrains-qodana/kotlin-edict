import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import org.intellij.lang.annotations.Language as HtmlLanguage
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtFile

enum class BooleanOperatorFamily(val displayName: String) {
    AND("and"),
    OR("or"),
    XOR("xor"),
}

fun mentionedBooleanOperatorFamilies(commentText: String): Set<BooleanOperatorFamily> {
    val text = commentText
        .removePrefix("//")
        .removePrefix("/*")
        .removeSuffix("*/")
        .lines()
        .joinToString(" ") { line -> line.trim().removePrefix("*").trimStart() }
        .trim()
    val families = mutableSetOf<BooleanOperatorFamily>()

    Regex("`(and|or|xor|&&|\\|\\|)`", RegexOption.IGNORE_CASE).findAll(text).forEach { match ->
        families += when (match.groupValues[1].lowercase()) {
            "and", "&&" -> BooleanOperatorFamily.AND
            "or", "||" -> BooleanOperatorFamily.OR
            else -> BooleanOperatorFamily.XOR
        }
    }
    Regex("\\bBoolean\\.(and|or|xor)\\b", RegexOption.IGNORE_CASE).findAll(text).forEach { match ->
        families += when (match.groupValues[1].lowercase()) {
            "and" -> BooleanOperatorFamily.AND
            "or" -> BooleanOperatorFamily.OR
            else -> BooleanOperatorFamily.XOR
        }
    }
    Regex("^(And|Or|Xor)\\b").find(text)?.groupValues?.get(1)?.let { name ->
        families += when (name) {
            "And" -> BooleanOperatorFamily.AND
            "Or" -> BooleanOperatorFamily.OR
            else -> BooleanOperatorFamily.XOR
        }
    }
    fun mentionsStandaloneSymbol(symbol: String): Boolean = text.indices.any { start ->
        if (!text.startsWith(symbol, start)) return@any false
        val before = text.substring(0, start).trimEnd().lastOrNull()
        val after = text.substring(start + symbol.length).trimStart().firstOrNull()
        before == null || after == null || before == '`' || after == '`'
    }
    if (mentionsStandaloneSymbol("&&")) families += BooleanOperatorFamily.AND
    if (mentionsStandaloneSymbol("||")) families += BooleanOperatorFamily.OR

    return families
}

fun booleanOperatorFamily(expression: KtBinaryExpression): BooleanOperatorFamily? {
    val operator = expression.operationReference.text
    val family = when (operator) {
        "&&", "and" -> BooleanOperatorFamily.AND
        "||", "or" -> BooleanOperatorFamily.OR
        "xor" -> BooleanOperatorFamily.XOR
        else -> return null
    }
    if (operator == "&&" || operator == "||") return family

    val left = expression.left ?: return null
    val isBoolean = analyze(left) {
        left.expressionType?.expandedSymbol?.getFQN() == "kotlin.Boolean"
    }
    return family.takeIf { isBoolean }
}

@HtmlLanguage("HTML")
val htmlDescription = """
    <html>
    <body>
        Reports comments that name a different Boolean operator family than the operator used by the
        immediately following Kotlin statement. Operator names in backticks, qualified Boolean operator
        names, leading capitalized operator names, and standalone or backticked short-circuit symbols
        are recognized. Boolean expressions embedded in comments are not treated as operator names.
    </body>
    </html>
""".trimIndent()

val mismatchedBooleanOperatorCommentInspection = localInspection { psiFile, inspection ->
    val ktFile = psiFile as? KtFile ?: return@localInspection
    val operatorRecords = ktFile.descendantsOfType<KtBinaryExpression>()
        .mapNotNull { expression ->
            booleanOperatorFamily(expression)?.let { family -> expression.textRange.startOffset to family }
        }
        .sortedBy { it.first }
        .toList()
    val andPrefix = IntArray(operatorRecords.size + 1)
    val orPrefix = IntArray(operatorRecords.size + 1)
    val xorPrefix = IntArray(operatorRecords.size + 1)
    operatorRecords.forEachIndexed { index, (_, family) ->
        andPrefix[index + 1] = andPrefix[index] + if (family == BooleanOperatorFamily.AND) 1 else 0
        orPrefix[index + 1] = orPrefix[index] + if (family == BooleanOperatorFamily.OR) 1 else 0
        xorPrefix[index + 1] = xorPrefix[index] + if (family == BooleanOperatorFamily.XOR) 1 else 0
    }

    fun firstRecordAtOrAfter(offset: Int): Int {
        var low = 0
        var high = operatorRecords.size
        while (low < high) {
            val middle = (low + high) / 2
            if (operatorRecords[middle].first < offset) low = middle + 1 else high = middle
        }
        return low
    }

    fun familiesInStatement(statement: PsiElement): Set<BooleanOperatorFamily> {
        val start = statement.textRange.startOffset
        val end = statement.textRange.endOffset
        val first = firstRecordAtOrAfter(start)
        val afterLast = firstRecordAtOrAfter(end)
        val result = mutableSetOf<BooleanOperatorFamily>()
        if (andPrefix[afterLast] > andPrefix[first]) result += BooleanOperatorFamily.AND
        if (orPrefix[afterLast] > orPrefix[first]) result += BooleanOperatorFamily.OR
        if (xorPrefix[afterLast] > xorPrefix[first]) result += BooleanOperatorFamily.XOR
        return result
    }

    val comments = ktFile.descendantsOfType<PsiComment>().toList()
    val nextStatementByComment = mutableMapOf<PsiComment, PsiElement>()
    comments.groupBy { it.parent }.forEach { (parent, siblingComments) ->
        val statements = parent?.children
            ?.sortedBy { child -> child.textRange.startOffset }
            ?: emptyList()
        var statementIndex = 0
        siblingComments.sortedBy { comment -> comment.textRange.startOffset }.forEach { comment ->
            while (
                statementIndex < statements.size &&
                statements[statementIndex].textRange.startOffset < comment.textRange.endOffset
            ) {
                statementIndex++
            }
            statements.getOrNull(statementIndex)?.let { statement ->
                nextStatementByComment[comment] = statement
            }
        }
    }

    comments.forEach { comment ->
        val mentionedFamilies = mentionedBooleanOperatorFamilies(comment.text)
        if (mentionedFamilies.size != 1) return@forEach

        val statement = nextStatementByComment[comment] ?: return@forEach
        val actualFamilies = familiesInStatement(statement)
        if (actualFamilies.size != 1 || actualFamilies == mentionedFamilies) return@forEach

        val mentioned = mentionedFamilies.single().displayName
        val actual = actualFamilies.single().displayName
        inspection.registerProblem(
            comment,
            "Comment names the Boolean '$mentioned' operator, but the following statement uses '$actual'",
        )
    }
}

listOf(
    InspectionKts(
        id = "boolean-operator-comment-names-wrong-operator",
        localTool = mismatchedBooleanOperatorCommentInspection,
        name = "Boolean operator comment names the wrong operator",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
