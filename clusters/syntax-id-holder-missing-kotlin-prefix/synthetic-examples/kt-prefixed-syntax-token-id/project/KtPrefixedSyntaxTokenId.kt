package org.jetbrains.kotlin

typealias SyntaxId = Int

object BasicElementTypeId {
    const val ERROR_ELEMENT: SyntaxId = 0
}

object KtTokenId {
    const val DOC_COMMENT: SyntaxId = BasicElementTypeId.ERROR_ELEMENT + 1
}
