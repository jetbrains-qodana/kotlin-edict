/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.showcase.report.output

/**
 * Receives report lines in the order they are written.
 */
fun interface ReportSink {
    fun write(line: String)
}

/**
 * A titled block of report lines.
 */
class ReportSection(val title: String, val lines: List<String>)

context(sink: ReportSink)
private fun writeSection(section: ReportSection, indent: Int) {
    sink.write(section.title)
    for (line in section.lines) sink.write(" ".repeat(indent) + line)
}

/**
 * Writes the sections of a report to [sink], separated by blank lines.
 */
fun writeReport(sections: List<ReportSection>, sink: ReportSink, indent: Int) {
    for ((index, section) in sections.withIndex()) {
        if (index > 0) sink.write("")
        context(sink) {
            writeSection(section, indent)
        }
    }
}
