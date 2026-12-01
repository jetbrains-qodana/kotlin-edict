fun printLabelsWithForEach(labels: Map<String, String>) {
    labels.keys.forEach { key ->
        println(labels.getValue(key))
    }
}
