class RangesBuilder {
    private var lastAppendedCharCode: Int = -1
    private val categories = mutableMapOf<Int, String>()

    /**
     * Appends the [charCode] as the end of a range of chars with the specified [categoryId].
     * Chars between the last appended char and [charCode] are considered to have the specified [categoryId].
     */
    fun rangeLast(charCode: Int, categoryId: String) {
        for (code in lastAppendedCharCode + 1..charCode) {
            categories[code] = categoryId
        }
        lastAppendedCharCode = charCode
    }
}
