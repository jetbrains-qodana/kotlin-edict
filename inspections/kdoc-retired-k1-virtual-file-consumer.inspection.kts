import com.intellij.psi.PsiClass
import com.intellij.psi.PsiElement
import com.intellij.psi.TokenType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.kdoc.lexer.KDocTokens
import org.jetbrains.kotlin.kdoc.psi.impl.KDocTag
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunction
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtUserType

val virtualFileFqName = "com.intellij.openapi.vfs.VirtualFile"
val paragraphBreak = Regex("""\n[^\S\n]*\n""")
val clause = Regex("""[^.!?;]+""")
val historicalWording = Regex(
    """\b(?:formerly|previously|historically|used to|at the time|back then)\b""" +
        """|\b(?:was|were)\s++(?:(?:only|once)\s++)?""" +
        """(?:accessed|called|consumed|deleted|dropped|read|removed|replaced|required|retired|used)\b""",
    RegexOption.IGNORE_CASE,
)
val nonCurrentConsumerWording = Regex(
    """\b(?:no longer|not|never|unlike|prior to|for compatibility)\b""",
    RegexOption.IGNORE_CASE,
)
val contrastedScope = Regex(""",\s*+(?:but\s++)?not\s++(?:for|from|in|on|when|with)\b""", RegexOption.IGNORE_CASE)
val activeConsumer = Regex(
    """\b(K1)(?:\s++(?:compiler|frontend))?(?:\s++(?:and|or)\s++[^.!?;:]{1,64}?)?""" +
        """\s++(?:(?:still|currently|also|directly)\s++)*+(?:access(?:es)?|calls?\b(?!\s++to\b)|consumes?|""" +
        """depend(?:s)?\s++on|inspect(?:s)?|reach(?:es)?|reads?|rely\s++on|relies\s++on|requires?|uses?)\b""",
)
val passiveConsumer = Regex(
    """\b(?:accessed|called|consumed|read|required|used)\s++(?:only\s++)?by\s++""" +
        """(?:[^.!?;:,]{1,64},\s*+){0,3}(?:[^.!?;:,]{1,64}?\s++(?:and|or)\s++|(?:and|or)\s++)?(K1)\b""" +
        """(?:\s++(?:compiler|frontend))?(?:\s++(?:itself|only))?\s*+""" +
        """(?=$|[,:()]|(?:and|or|as|during|for|from|in|on|to|when|where|while|with)\b)""",
    RegexOption.IGNORE_CASE,
)
val removalAction = Regex(
    """(?:^|:)\s*+(?:(?:please|then)\s++)?(?:remove|delete|drop|retire)\b""" +
        """|\b(?:can|could|may|must|should|will)\s++be\s++(?:removed|deleted|dropped|retired)\b""",
    RegexOption.IGNORE_CASE,
)
val retentionAction = Regex(
    """(?:^|:)\s*+(?:(?:please|then)\s++)?(?:keep|retain|preserve|leave)\b""" +
        """|\b(?:must|should)\s++(?:remain|stay|be\s++(?:kept|retained|preserved|left))\b""",
    RegexOption.IGNORE_CASE,
)
val migrationCondition = Regex("""\b(once|until|after|when)\s++(?:the\s++)?(K1)\b(?!\s++(?:removal|retirement)\b)""")
val descriptiveTags = setOf("constructor", "param", "property", "receiver", "return", "throws", "exception")

fun KtCallableDeclaration.signatureTypes(): Sequence<KtTypeReference> = sequence {
    typeReference?.let { yield(it) }
    receiverTypeReference?.let { yield(it) }
    if (this@signatureTypes is KtFunction) {
        for (parameter in valueParameters) {
            parameter.typeReference?.let { yield(it) }
        }
    }
}

fun KtDeclaration.exposesVirtualFile(typeNames: Set<String>): Boolean {
    val types = when (this) {
        is KtClassOrObject -> sequence {
            primaryConstructor?.let { yieldAll(it.signatureTypes()) }
            for (constructor in secondaryConstructors) yieldAll(constructor.signatureTypes())
            for (member in declarations) {
                if (member is KtCallableDeclaration) yieldAll(member.signatureTypes())
            }
        }
        is KtCallableDeclaration -> signatureTypes()
        else -> return false
    }
    return types.any { type ->
        type.descendantsOfType<KtUserType>().any { userType ->
            userType.referencedName in typeNames &&
                (userType.referenceExpression?.mainReference?.resolve() as? PsiClass)?.qualifiedName == virtualFileFqName
        }
    }
}

fun KDocTag.consumerTextTokens(): List<PsiElement> {
    val prose = buildString {
        var token = node.firstChildNode
        while (token != null && token.psi !is KDocTag) {
            val kind = token.elementType
            val text = token.text
            if (kind == KDocTokens.TEXT || kind == TokenType.WHITE_SPACE || kind == KDocTokens.KDOC_LPAR || kind == KDocTokens.KDOC_RPAR) {
                append(text)
            } else {
                for (character in text) append(if (character == '\n') '\n' else ' ')
            }
            token = token.treeNext
        }
    }
    if (!prose.contains("K1")) return emptyList()

    val mentions = BooleanArray(prose.length)
    var offset = 0
    for (paragraph in prose.split(paragraphBreak)) {
        if (!paragraph.trimStart().startsWith('>')) {
            for (sentence in clause.findAll(paragraph)) {
                val start = offset + sentence.range.first
                val wording = sentence.value
                val affirmative = wording.substring(0, contrastedScope.find(wording)?.range?.first ?: wording.length)
                val historicalStart = historicalWording.find(affirmative)?.range?.first
                val removalEnd = removalAction.find(affirmative)?.range?.last ?: affirmative.length
                val retentionEnd = retentionAction.find(affirmative)?.range?.last ?: affirmative.length
                val firstActionEnd = minOf(removalEnd, retentionEnd)
                if (firstActionEnd < affirmative.length) {
                    for (match in migrationCondition.findAll(affirmative, firstActionEnd + 1)) {
                        val conditionStart = match.range.first
                        if (historicalStart != null && historicalStart < conditionStart) break
                        val isRetentionDeadline = retentionEnd < conditionStart && match.groupValues[1] == "until"
                        if (removalEnd >= conditionStart && !isRetentionDeadline) continue
                        val group = match.groups[2] ?: continue
                        mentions[start + group.range.first] = true
                    }
                }
                if (historicalStart != null || nonCurrentConsumerWording.containsMatchIn(affirmative)) continue
                for (match in activeConsumer.findAll(affirmative)) {
                    val group = match.groups[1] ?: continue
                    mentions[start + group.range.first] = true
                }
                for (match in passiveConsumer.findAll(affirmative)) {
                    val group = match.groups[1] ?: continue
                    if (group.value == "K1") mentions[start + group.range.first] = true
                }
            }
        }
        offset += paragraph.length
        offset = paragraphBreak.matchAt(prose, offset)?.range?.let { it.last + 1 } ?: offset
    }

    return buildList {
        var token = node.firstChildNode
        var tokenStart = 0
        while (token != null && tokenStart < prose.length) {
            val tokenEnd = tokenStart + token.textLength
            if (token.elementType == KDocTokens.TEXT && (tokenStart until tokenEnd).any { mentions[it] }) {
                add(token.psi)
            }
            tokenStart = tokenEnd
            token = token.treeNext
        }
    }
}

val checkKdoc = localInspection { psiFile, inspection ->
    val ktFile = psiFile as? KtFile ?: return@localInspection
    val typeNames = buildSet {
        add("VirtualFile")
        for (directive in ktFile.importDirectives) {
            if (directive.importedFqName?.asString() == virtualFileFqName) directive.aliasName?.let { add(it) }
        }
    }
    for (declaration in ktFile.descendantsOfType<KtDeclaration>()) {
        val doc = declaration.docComment ?: continue
        if (!doc.text.contains("K1")) continue
        val targets = buildList {
            addAll(doc.getDefaultSection().consumerTextTokens())
            for (section in doc.getAllSections()) {
                for (tag in section.children.filterIsInstance<KDocTag>()) {
                    if (tag.name in descriptiveTags) addAll(tag.consumerTextTokens())
                }
            }
        }
        if (targets.isEmpty() || !declaration.exposesVirtualFile(typeNames)) continue
        for (target in targets) {
            inspection.registerProblem(target, "KDoc names the retired K1 frontend as a current consumer or migration blocker.")
        }
    }
}

listOf(
    InspectionKts(
        id = "kdoc-retired-k1-virtual-file-consumer",
        localTool = checkKdoc,
        language = "kotlin",
        name = "Retired K1 frontend named as a VirtualFile consumer",
        htmlDescription = """
            Reports KDoc prose on declarations with IntelliJ <code>VirtualFile</code> in an explicit signature
            (including a class's own member signatures) that describes the retired K1 frontend as a current
            consumer or a prerequisite for removing an API. Keep current consumer lists and migration
            conditions aligned with the supported frontend. Historical references are not the target of this check.
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
