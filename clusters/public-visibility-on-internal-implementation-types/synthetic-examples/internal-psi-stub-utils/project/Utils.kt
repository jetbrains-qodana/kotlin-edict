package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.util.io.StringRef

internal object Utils {
    fun wrapStrings(names: List<String>): Array<StringRef> = if (names.isEmpty())
        StringRef.EMPTY_ARRAY
    else
        Array(names.size) { index -> StringRef.fromString(names[index])!! }
}
