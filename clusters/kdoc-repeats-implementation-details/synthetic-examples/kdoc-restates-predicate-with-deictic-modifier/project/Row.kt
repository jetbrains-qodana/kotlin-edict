interface Row {
    /** Whether this row matches the specified [filter]. */
    fun matchesFilter(filter: RowFilter): Boolean
}

interface RowFilter {
    fun accepts(row: Row): Boolean
}
