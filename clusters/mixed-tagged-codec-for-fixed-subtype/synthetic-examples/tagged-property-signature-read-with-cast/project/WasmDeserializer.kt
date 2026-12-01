package org.jetbrains.kotlin.backend.wasm.serialization

import java.io.DataInputStream
import java.io.InputStream

class WasmDeserializer(inputStream: InputStream, private val skipLocalNames: Boolean = false) {
    private val input: MyByteReader = MyByteReader(inputStream)
    private val deserializedReferences: MutableList<Any?> = mutableListOf()

    private fun deserializeAccessorSignature(): IdSignature.AccessorSignature {
        val propertySignature = deserializeIdSignature() as IdSignature.CommonSignature
        val accessorSignature = deserializeCommonSignature()
        return IdSignature.AccessorSignature(propertySignature, accessorSignature)
    }

    private fun deserializeIdSignature(): IdSignature = deserializeReference {
        withTag { tag ->
            when (tag) {
                IdSignatureTags.ACCESSOR -> deserializeAccessorSignature()
                IdSignatureTags.COMMON -> deserializeCommonSignature()
                IdSignatureTags.COMPOSITE -> deserializeCompositeSignature()
                else -> tagError(tag)
            }
        }
    }

    private fun deserializeCompositeSignature(): IdSignature.CompositeSignature {
        val container = deserializeIdSignature()
        val inner = deserializeIdSignature()
        return IdSignature.CompositeSignature(container, inner)
    }

    private fun deserializeCommonSignature(): IdSignature.CommonSignature =
        withFlags { flags ->
            val packageFqName = deserializeString()
            val declarationFqName = deserializeString()
            val id = if (flags.consume()) null else deserializeLong()
            val mask = deserializeLong()
            val description = if (flags.consume()) null else deserializeString()
            IdSignature.CommonSignature(packageFqName, declarationFqName, id, mask, description)
        }

    private fun deserializeString(): String = deserializeReference {
        withFlags {
            if (it.consume()) {
                val length = deserializeInt()
                String(input.readBytes(length))
            } else {
                val lengthBytes = deserializeInt()
                val bytes = input.readBytes(lengthBytes)
                val length = lengthBytes / Char.SIZE_BYTES
                val charArray = CharArray(length)
                for (index in 0..<length) {
                    val high = bytes[index * Char.SIZE_BYTES].toInt() and 0xFF
                    val low = bytes[index * Char.SIZE_BYTES + 1].toInt() and 0xFF
                    val code = high or (low shl Byte.SIZE_BITS)
                    charArray[index] = code.toChar()
                }
                String(charArray)
            }
        }
    }

    private fun deserializeInt() = input.readUInt32().toInt()

    private fun deserializeLong() = input.readUInt64().toLong()

    private inline fun <T> withTag(deserializeFunc: (UInt) -> T) =
        deserializeFunc(input.readUByte().toUInt())

    private inline fun <T> withFlags(deserializeFunc: (Flags) -> T) =
        deserializeFunc(Flags(input.readUByte().toUInt()))

    private inline fun <reified T> deserializeReference(crossinline deserializeFunc: () -> T): T {
        val index = deserializeInt()
        return if (index == ReferenceTags.IN_PLACE) {
            val currentIndex = deserializedReferences.size
            deserializedReferences.add(null)
            deserializeFunc().also { deserializedReferences[currentIndex] = it }
        } else {
            val obj = deserializedReferences[index]
            check(obj != null) { "Recursive deserialization" }
            deserializedReferences[index] as T
        }
    }

    private fun tagError(tag: UInt): Nothing = error("Invalid tag: $tag")

    class Flags(private var flags: UInt) {
        operator fun get(index: Int): Boolean {
            if (index >= UByte.SIZE_BITS) {
                error("Flags structure can't have more than ${UByte.SIZE_BITS} flags")
            }
            return (flags and (1U shl index)) != 0U
        }

        fun consume(): Boolean {
            val result = this[0]
            flags = flags shr 1
            return result
        }
    }
}

private object IdSignatureTags {
    const val ACCESSOR = 0u
    const val COMMON = 1u
    const val COMPOSITE = 2u
}

private object ReferenceTags {
    const val IN_PLACE = -1
}

private sealed class IdSignature {
    class CommonSignature(
        val packageFqName: String,
        val declarationFqName: String,
        val id: Long?,
        val mask: Long,
        val description: String?,
    ) : IdSignature()

    class AccessorSignature(val propertySignature: CommonSignature, val accessorSignature: CommonSignature) : IdSignature()

    class CompositeSignature(val container: IdSignature, val inner: IdSignature) : IdSignature()
}

private class MyByteReader(inputStream: InputStream) {
    private val input = DataInputStream(inputStream)

    fun readUByte(): UByte = input.readUnsignedByte().toUByte()

    fun readUInt32(): UInt = Integer.reverseBytes(input.readInt()).toUInt()

    fun readUInt64(): ULong = java.lang.Long.reverseBytes(input.readLong()).toULong()

    fun readBytes(amount: Int?): ByteArray = ByteArray(requireNotNull(amount)).also { input.readFully(it) }
}