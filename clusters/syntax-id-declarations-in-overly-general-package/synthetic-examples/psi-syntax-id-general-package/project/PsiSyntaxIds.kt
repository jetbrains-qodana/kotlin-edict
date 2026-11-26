package org.jetbrains.kotlin

open class IElementType(val index: Short)
class KtToken(index: Short, val tokenId: Int) : IElementType(index)
annotation class KtImplementationDetail

private const val NO_ID: Int = -1
private val indexToId: IntArray = intArrayOf()

@KtImplementationDetail
fun IElementType.syntaxId(): Int =
    when {
        this is KtToken -> tokenId
        index < indexToId.size -> indexToId[index.toInt()]
        else -> NO_ID
    }
