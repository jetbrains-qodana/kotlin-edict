package org.jetbrains.kotlin.syntax

import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtImplementationDetail

@KtImplementationDetail
fun IElementType.syntaxId(): SyntaxId =
    when {
        index >= 0 && index < indexToSyntaxId.size -> indexToSyntaxId[index.toInt()]
        else -> BasicSyntaxElementTypeIds.NO_ID
    }

/**
 * The inverse of [syntaxId].
 *
 * @receiver An ID from `core:language.syntax`.
 * @return The PSI element type with the given ID, or `null` if there is no such element type (e.g., for [BasicSyntaxElementTypeIds.NO_ID]).
 * Useful for getting the name of an element (e.g., a modifier keyword for diagnostic messages) by its ID.
 */
@KtImplementationDetail
fun SyntaxId.elementType(): IElementType? = syntaxIdToElementType.getOrNull(this)

private val elementTypesWithSyntaxIds: List<Pair<IElementType, SyntaxId>> = listOf(
    KtTokens.PRIVATE_KEYWORD to KotlinSyntaxTokenIds.PRIVATE_MODIFIER,
    KtTokens.DOC_COMMENT to KotlinSyntaxTokenIds.DOC_COMMENT,
    TokenType.WHITE_SPACE to BasicSyntaxElementTypeIds.WHITE_SPACE,
    TokenType.BAD_CHARACTER to BasicSyntaxElementTypeIds.BAD_CHARACTER,
    TokenType.ERROR_ELEMENT to BasicSyntaxElementTypeIds.ERROR_ELEMENT,
)

private val indexToSyntaxId: IntArray = run {
    val maxIndex = elementTypesWithSyntaxIds.maxOf { it.first.index.toInt() }
    IntArray(maxIndex + 1).apply {
        for (entry in elementTypesWithSyntaxIds) {
            val elementType: IElementType = entry.first
            this[elementType.index.toInt()] = entry.second
        }
    }
}

private val syntaxIdToElementType: Array<IElementType?> = run {
    val maxId = elementTypesWithSyntaxIds.maxOf { it.second }
    arrayOfNulls<IElementType>(maxId + 1).apply {
        for ((elementType, id) in elementTypesWithSyntaxIds) {
            this[id] = elementType
        }
    }
}
