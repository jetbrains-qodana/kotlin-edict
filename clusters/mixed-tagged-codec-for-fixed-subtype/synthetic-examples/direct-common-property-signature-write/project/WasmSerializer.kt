package org.jetbrains.kotlin.backend.wasm.serialization

import java.io.DataOutputStream
import java.io.OutputStream
import java.util.IdentityHashMap

class WasmSerializer(outputStream: OutputStream) {
    private val body = ByteWriter(outputStream)
    private val serializedReferenceIndexes = IdentityHashMap<Any, Int>()

    private fun serializeAccessorSignature(accessor: IdSignature.AccessorSignature) {
        with(accessor) {
            serializeCommonSignature(propertySignature)
            serializeCommonSignature(accessorSignature)
        }
    }

    private fun serializeIdSignature(idSignature: IdSignature) = serializeAsReference(idSignature) {
        when (idSignature) {
            is IdSignature.AccessorSignature -> withTag(IdSignatureTags.ACCESSOR) { serializeAccessorSignature(idSignature) }
            is IdSignature.CommonSignature -> withTag(IdSignatureTags.COMMON) { serializeCommonSignature(idSignature) }
            is IdSignature.CompositeSignature -> withTag(IdSignatureTags.COMPOSITE) { serializeCompositeSignature(idSignature) }
        }
    }

    private fun serializeCommonSignature(common: IdSignature.CommonSignature) {
        with(common) {
            withFlags(id == null, description == null) {
                serializeString(packageFqName)
                serializeString(declarationFqName)
                id?.let { serializeLong(it) }
                serializeLong(mask)
                description?.let { serializeString(it) }
            }
        }
    }

    private fun serializeCompositeSignature(composite: IdSignature.CompositeSignature) {
        with(composite) {
            serializeIdSignature(container)
            serializeIdSignature(inner)
        }
    }

    private fun serializeByteArray(bytes: ByteArray) {
        serializeInt(bytes.size)
        body.writeBytes(bytes)
    }

    private fun serializeString(str: String) {
        serializeAsReference(str) {
            val chars = str.toCharArray()
            if (chars.none { it.isSurrogate() }) {
                withFlags(true) {
                    serializeByteArray(str.toByteArray())
                }
            } else {
                val charsByteArray = ByteArray(chars.size * Char.SIZE_BYTES)
                var index = 0
                for (char in chars) {
                    val code = char.code
                    charsByteArray[index * Char.SIZE_BYTES] = (code and 0xFF).toByte()
                    charsByteArray[index * Char.SIZE_BYTES + 1] = (code ushr Byte.SIZE_BITS).toByte()
                    index++
                }
                withFlags(false) {
                    serializeByteArray(charsByteArray)
                }
            }
        }
    }

    private fun serializeInt(int: Int) {
        body.writeUInt32(int.toUInt())
    }

    private fun serializeLong(long: Long) {
        body.writeUInt64(long.toULong())
    }

    private fun withTag(tag: UInt, serializeFunc: () -> Unit) {
        body.writeUByte(tag.toUByte())
        serializeFunc()
    }

    private fun withFlags(vararg flags: Boolean, serializeFunc: () -> Unit) {
        if (flags.size > 8) {
            error("Can't pack more than 8 flags in a single byte")
        }
        body.writeUByte(flagsToUByte(flags))
        serializeFunc()
    }

    private fun flagsToUByte(flags: BooleanArray): UByte {
        var result = 0U
        flags.forEachIndexed { index, flag ->
            if (flag) result = result or (1U shl index)
        }
        return result.toUByte()
    }

    private inline fun serializeAsReference(obj: Any, crossinline serializeFunc: () -> Unit) {
        val index = serializedReferenceIndexes[obj]
        if (index == null) {
            serializeInt(ReferenceTags.IN_PLACE)
            serializedReferenceIndexes[obj] = serializedReferenceIndexes.size
            serializeFunc()
        } else {
            serializeInt(index)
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

private open class ByteWriter(outputStream: OutputStream) {
    private val output = DataOutputStream(outputStream)

    fun writeUByte(value: UByte) = output.writeByte(value.toInt())

    fun writeUInt32(value: UInt) = output.writeInt(Integer.reverseBytes(value.toInt()))

    fun writeUInt64(value: ULong) = output.writeLong(java.lang.Long.reverseBytes(value.toLong()))

    fun writeBytes(value: ByteArray) = output.write(value)
}