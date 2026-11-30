package org.jetbrains.kotlin.cli

import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.MessageCollector

private fun MessageCollector.reportUnsupportedOption(message: String) {
    report(CompilerMessageSeverity.ERROR, message)
}

private fun checkTarget(collector: MessageCollector) {
    collector.reportUnsupportedOption("This flag is supported only for JVM targets.")
}
