class PropertyAnnotationComparer {
    fun haveEqualExtensionCounts(old: PropertyMetadata, new: PropertyMetadata): Boolean {
        if (old.getExtensionCount(BuiltInsProtoBuf.propertySetterAnnotation) != new.getExtensionCount(BuiltInsProtoBuf.propertySetterAnnotation)) {
            return false
        }
        return true
    }
}

class PropertyMetadata(private val counts: Map<String, Int>) {
    fun getExtensionCount(annotation: String): Int = counts[annotation] ?: 0
}

object BuiltInsProtoBuf {
    const val propertySetterAnnotation = "propertySetterAnnotation"
}
