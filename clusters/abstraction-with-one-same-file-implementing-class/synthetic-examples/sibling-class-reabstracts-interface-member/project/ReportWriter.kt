interface ReportWriter {
    fun formatTitle(title: String): String
    fun writeReport(report: String)
}

abstract class TitledReportWriter : ReportWriter {
    override fun formatTitle(title: String): String = "Report: $title"
    abstract override fun writeReport(report: String)
}
