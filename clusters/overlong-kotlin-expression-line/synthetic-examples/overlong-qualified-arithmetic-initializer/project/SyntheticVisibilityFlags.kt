class SyntheticVisibilityFlags {
    fun encode(extraFlags: Int, visibilityFlagsValue: Int): Int {
        fun addSyntheticClassVisibilityFlags(): Int {
            val maxVisibilityBits =
                1 + JvmAnnotationNames.METADATA_SYNTHETIC_CLASS_VISIBILITY_BIT_LAST - JvmAnnotationNames.METADATA_SYNTHETIC_CLASS_VISIBILITY_BIT_FIRST
            assert(visibilityFlagsValue in 0 until (1 shl maxVisibilityBits)) {
                "Visibility flag value is out of range: $visibilityFlagsValue"
            }
            return extraFlags or (visibilityFlagsValue shl JvmAnnotationNames.METADATA_SYNTHETIC_CLASS_VISIBILITY_BIT_FIRST)
        }
        return addSyntheticClassVisibilityFlags()
    }
}

private object JvmAnnotationNames {
    const val METADATA_SYNTHETIC_CLASS_VISIBILITY_BIT_FIRST = 8
    const val METADATA_SYNTHETIC_CLASS_VISIBILITY_BIT_LAST = 10
}
