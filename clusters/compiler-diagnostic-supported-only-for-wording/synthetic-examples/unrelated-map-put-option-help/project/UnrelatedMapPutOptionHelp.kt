package org.jetbrains.kotlin.cli

private fun recordOptionHelp(helpByOption: MutableMap<String, String>) {
    helpByOption.put("-jvm-target", "This option is supported only for JVM targets.")
}
