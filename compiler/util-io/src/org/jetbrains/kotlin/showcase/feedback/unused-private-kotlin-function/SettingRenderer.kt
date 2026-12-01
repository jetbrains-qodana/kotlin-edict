package org.jetbrains.kotlin.showcase.feedback.unusedPrivateKotlinFunction

private fun renderValue(value: Int): String = value.toString()
private fun renderValue(value: Boolean): String = if (value) "yes" else "no"

fun renderSetting(enabled: Boolean): String = renderValue(enabled)
