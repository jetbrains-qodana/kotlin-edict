class QueueSnapshot(val entries: List<Int>)

internal operator fun QueueSnapshot.iterator(): Iterator<Int> = entries.iterator()

fun sumEntries(snapshot: QueueSnapshot): Int {
    var total = 0
    for (entry in snapshot) {
        total += entry
    }
    return total
}
