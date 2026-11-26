package org.jetbrains.kotlin

private object KDocTokenId {
    const val CODE_SPAN_TEXT: Int = 100
}

object KDocNodeTypeId {
    const val KDOC_SECTION: Int = KDocTokenId.CODE_SPAN_TEXT + 1
    const val KDOC_TAG: Int = KDOC_SECTION + 1
    const val KDOC_NAME: Int = KDOC_TAG + 1
}
