package org.jetbrains.kotlin.cli

import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.MessageCollector

private fun reportInvalidTarget(collector: MessageCollector, target: String) {
    collector.report(
        CompilerMessageSeverity.ERROR,
        when (target) {
            "wasm" -> "This option is supported only for JVM targets."
            else -> "The selected target does not recognize this option."
        },
    )
}
