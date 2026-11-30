import java.io.File

interface KaptLogger {
    fun info(message: String)
}

private fun dumpProcessorStats(reportFile: File, logger: (String) -> Unit) {
    logger("Dumping Kapt Annotation Processing performance report to ${reportFile.absolutePath}")
    reportFile.writeText("Kapt Annotation Processing performance report:")
}

fun writeProcessorReport(reportFile: File?, logger: KaptLogger) {
    reportFile?.let { dumpProcessorStats(it, logger::info) }
}
