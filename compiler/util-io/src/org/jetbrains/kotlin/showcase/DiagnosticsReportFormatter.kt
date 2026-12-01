/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.showcase.report

import kotlin.reflect.KClass
import kotlin.reflect.KProperty

/**
 * Severity of a reported diagnostic, ordered from the least to the most severe.
 */
enum class DiagnosticSeverity { INFO, WARNING, ERROR }

/**
 * One diagnostic of a compilation, with the class of the factory that created it and its position in the source file.
 */
class ReportedDiagnostic(
    val severity: DiagnosticSeverity,
    val factory: KClass<*>,
    val filePath: String,
    val line: Int,
    val message: String,
)

/**
 * Counts of one compilation's diagnostics by severity and the time the compilation took; this is a data class.
 */
data class DiagnosticSummary(val errors: Int, val warnings: Int, val infos: Int, val durationMillis: Long)

fun formatDuration(millis: Long): String =
    if (millis < 1000) "$millis ms" else "${millis / 1000}.${millis % 1000 / 100} s"

/**
 * Formats the diagnostics of one compilation as a plain-text report.
 *
 * A [DiagnosticsReportFormatter] keeps no state between reports, and one instance can be shared by parallel compilations.
 */
class DiagnosticsReportFormatter(private val lineWidth: Int) {
    /**
     * The first line of a report: the compilation, its diagnostic counts and how long it took.
     *
     * @param compilationName the compilation name.
     */
    fun formatHeader(compilationName: String, summary: DiagnosticSummary): String =
        "$compilationName: ${summary.errors} errors, ${summary.warnings} warnings, ${summary.infos} infos " +
            "in ${formatDuration(summary.durationMillis)}"

    fun formatReport(compilationName: String, diagnostics: List<ReportedDiagnostic>, summary: DiagnosticSummary): String =
        buildString {
            appendLine(formatHeader(compilationName, summary))
            for (diagnostic in diagnostics) appendLine(formatLine(diagnostic))
        }

    @Deprecated(
        "Use formatReport, which also reports the compilation time.",
        ReplaceWith("formatReport(compilationName, diagnostics, summary)"),
    )
    fun formatDiagnostics(diagnostics: List<ReportedDiagnostic>): String =
        diagnostics.joinToString(separator = "\n", transform = ::formatLine)

    @Suppress("DEPRECATION")
    fun formatWithoutTiming(diagnostics: List<ReportedDiagnostic>): String = formatDiagnostics(diagnostics)

    private fun formatLine(diagnostic: ReportedDiagnostic): String {
        val location = "${diagnostic.filePath}:${diagnostic.line}"
        val line = "${diagnostic.severity.name.lowercase()} $location ${diagnostic.message}"
        return if (line.length <= lineWidth) line else line.take(lineWidth - 3) + "..."
    }
}
