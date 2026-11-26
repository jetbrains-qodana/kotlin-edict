package org.jetbrains.kotlin.js.parser.sourcemaps

object ECMA426BasedSourceMapParser {
    private data class Vlq(val digitList: VlqDigitList, val endPosition: Int)

    @JvmInline
    private value class VlqDigitList(val digits: List<VlqDigit>)

    /**
     * @see <a href="https://tc39.es/ecma426/#sec-base64-vlq">Section 6: Base64 VLQ</a>
     */
    @JvmInline
    private value class TerminalDigit(override val value: UInt) : VlqDigit

    /**
     * @see <a href="https://tc39.es/ecma426/#sec-base64-vlq">Section 6: Base64 VLQ</a>
     */
    @JvmInline
    private value class ContinuationDigit(override val value: UInt) : VlqDigit

    /**
     * @see <a href="https://tc39.es/ecma426/#sec-VLQUnsignedValue">Section 6.2: VLQUnsignedValue</a>
     */
    private fun vlqUnsignedValue(vlq: Vlq): ParsingResult<UInt> {
        val value = vlqUnsignedValue(vlq.digitList, vlq.endPosition).ifFailure { return it }
        if (value > UInt.MAX_VALUE.toULong()) {
            return Failure("VLQ value exceeds maximum unsigned integer limit at position ${vlq.endPosition}")
        }
        return Success(value.toUInt())
    }

    /**
     * @see <a href="https://tc39.es/ecma426/#sec-VLQUnsignedValue">Section 6.2: VLQUnsignedValue</a>
     */
    private fun vlqUnsignedValue(digitList: VlqDigitList, endPosition: Int): ParsingResult<ULong> {
        val terminal = digitList.digits.last() as TerminalDigit
        var right = vlqUnsignedValue(terminal)
        for (digit in digitList.digits.asReversed().drop(1)) {
            val left = vlqUnsignedValue(digit as ContinuationDigit)
            if (right > (UInt.MAX_VALUE.toULong() - left) / 32uL) {
                return Failure("VLQ value exceeds maximum unsigned integer limit at position $endPosition")
            }
            right = left + right * 32uL
        }
        return Success(right)
    }

    /**
     * @see <a href="https://tc39.es/ecma426/#sec-VLQUnsignedValue">Section 6.2: VLQUnsignedValue</a>
     */
    private fun vlqUnsignedValue(digit: TerminalDigit): ULong {
        // 1. Let digit be the character matched by this production.
        // 2. Let value be the integer corresponding to digit, according to the base64 encoding as defined by IETF RFC 4648.
        // 3. Assert: value < 32.
        require(digit.value < 32u)
        // 4. Return value.
        return digit.value.toULong()
    }

    /**
     * @see <a href="https://tc39.es/ecma426/#sec-VLQUnsignedValue">Section 6.2: VLQUnsignedValue</a>
     */
    private fun vlqUnsignedValue(digit: ContinuationDigit): ULong {
        // 1. Let digit be the character matched by this production.
        // 2. Let value be the integer corresponding to digit, according to the base64 encoding as defined by IETF RFC 4648.
        // 3. Assert: 32 ≤ value < 64.
        require(digit.value in 32u..<64u)
        // 4. Return value - 32.
        return (digit.value - 32u).toULong()
    }

    private sealed interface VlqDigit { val value: UInt }

    private sealed interface ParsingResult<out T> {
        inline fun <R> ifFailure(block: (Failure) -> R): T where T : R = when (this) {
            is Failure -> block(this)
            is Success -> value
        }
    }
    private data class Success<T>(val value: T) : ParsingResult<T>
    private data class Failure(val message: String) : ParsingResult<Nothing>
}
