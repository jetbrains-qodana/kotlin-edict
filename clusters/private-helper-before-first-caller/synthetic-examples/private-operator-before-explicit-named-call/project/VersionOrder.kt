class VersionOrder(private val major: Int) {
    private operator fun compareTo(other: VersionOrder): Int = major.compareTo(other.major)

    fun orderingAgainst(other: VersionOrder): Int = compareTo(other)
}
