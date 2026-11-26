/** Whether the [entries] are strictly increasing. */
fun isIncreasing(entries: List<Int>): Boolean = entries.zipWithNext().all { (left, right) -> left < right }
