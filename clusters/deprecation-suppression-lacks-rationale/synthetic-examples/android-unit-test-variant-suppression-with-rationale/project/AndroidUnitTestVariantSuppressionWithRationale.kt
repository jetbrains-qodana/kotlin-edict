open class AndroidVariant
class DeprecatedAndroidUnitTestVariant : AndroidVariant()

fun collectAndroidUnitTestTasks(variant: AndroidVariant) {
    @Suppress("TYPEALIAS_EXPANSION_DEPRECATION")
    if (variant is DeprecatedAndroidUnitTestVariant) {
        // There is no API for getting the Android unit test tasks from the variant, so the deprecated type must remain.
        println(variant)
    }
}
