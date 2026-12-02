package org.jetbrains.kotlin.syntax

typealias SyntaxId = Int

object SyntaxBasicElementTypeIds {
    const val ERROR_ELEMENT: SyntaxId = 0
}

object SyntaxTokenIds {
    const val DOC_COMMENT: SyntaxId = SyntaxBasicElementTypeIds.ERROR_ELEMENT + 1
}
