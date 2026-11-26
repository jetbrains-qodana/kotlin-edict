package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubInputStream
import com.intellij.psi.stubs.StubOutputStream

internal enum class KotlinConstantValueKind {
    NULL, BOOLEAN, CHAR, BYTE, SHORT, INT, LONG, DOUBLE, FLOAT, ENUM, KCLASS, STRING, ARRAY, UBYTE, USHORT, UINT, ULONG, ANNO;
}

private fun StubOutputStream.writeConstantKind(kind: KotlinConstantValueKind?) {
    val value = kind?.ordinal?.plus(1) ?: 0
    writeVarInt(value)
}

private fun StubInputStream.readConstantKind(): KotlinConstantValueKind? {
    val kind = readVarInt()
    if (kind == 0) return null
    return KotlinConstantValueKind.entries[kind - 1]
}
