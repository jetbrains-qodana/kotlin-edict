class CharacterCodingException

interface Utf8Decoder {
    /**
     * Returns code point corresponding to UTF-16 surrogate pair,
     * where the first of the pair is the [high] and the second is in the [string] at the [index].
     * Returns zero if the pair is malformed and [throwOnMalformed] is false.
     *
     * @throws CharacterCodingException if the pair is malformed and [throwOnMalformed] is true.
     */
    fun codePointFromSurrogate(
        string: String,
        high: Int,
        index: Int,
        endIndex: Int,
        throwOnMalformed: Boolean,
    ): Int
}
