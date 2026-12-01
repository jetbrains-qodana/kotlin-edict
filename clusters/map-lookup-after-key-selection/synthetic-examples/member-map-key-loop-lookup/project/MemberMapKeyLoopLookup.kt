class MemberLabelCatalog(private val labels: Map<String, String>) {
    fun printLabels() {
        for (key in labels.keys) {
            println(labels[key])
        }
    }
}
