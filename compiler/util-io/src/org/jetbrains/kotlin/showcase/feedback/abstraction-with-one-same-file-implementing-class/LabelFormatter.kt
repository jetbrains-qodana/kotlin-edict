package org.jetbrains.kotlin.showcase.feedback.abstractionWithOneSameFileImplementingClass

abstract class LabelFormatter {
    enum class Style { SHORT, LONG }

    abstract fun format(style: Style): String
}

class AccountLabelFormatter : LabelFormatter() {
    override fun format(style: LabelFormatter.Style): String = when (style) {
        LabelFormatter.Style.SHORT -> "Acct"
        LabelFormatter.Style.LONG -> "Account"
    }
}
