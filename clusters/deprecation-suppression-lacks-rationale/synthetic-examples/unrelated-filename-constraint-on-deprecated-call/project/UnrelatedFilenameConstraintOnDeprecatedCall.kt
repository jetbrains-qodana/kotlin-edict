@Deprecated("Use uploadJsonReport instead")
private fun publishJsonReport(fileName: String) = println(fileName)

@Suppress("DEPRECATION")
fun publishDashboardReport() {
    // The dashboard only accepts report.json as the filename.
    publishJsonReport(fileName = "report.json")
}
