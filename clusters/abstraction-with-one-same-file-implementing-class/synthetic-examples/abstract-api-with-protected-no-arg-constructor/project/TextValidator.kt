abstract class TextValidator protected constructor() {
    abstract fun isValid(text: String): Boolean
}

class NonEmptyTextValidator : TextValidator() {
    override fun isValid(text: String): Boolean = text.length > 0
}
