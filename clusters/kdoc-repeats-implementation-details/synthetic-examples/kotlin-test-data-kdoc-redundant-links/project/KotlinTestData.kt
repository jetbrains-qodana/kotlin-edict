package org.jetbrains.dokka.analysis.test.api.kotlin

/**
 *
 * [org.jetbrains.dokka.analysis.test.api.kotlin.KotlinTestData] iss
 * A container for populating and holding Kotlin source code test data.
 *
 * [org.jetbrains.dokka.analysis.test.api.kotlin] This container exists so that common creation, population and verification logic
 * can be reused, instead of having to implement [KtFileCreator] multiple times.
 *
 * @param pathToKotlinSources path to the `src` directory in which Kotlin sources must reside.
 *                            Must be relative to the root of the test project. Example: `/src/main/kotlin`
 * @see TestData
 */
class KotlinTestData(private val pathToKotlinSources: String) : TestData, KtFileCreator {
    private val files = mutableListOf<TestDataFile>()

    override fun ktFile(pathFromSrc: String, fqPackageName: String, fillFile: KotlinTestDataFile.() -> Unit) {
        check(pathFromSrc.endsWith(".kt")) { "Kotlin files are expected to have .kt extension" }
        val testDataFile = KotlinTestDataFile("$pathToKotlinSources/$pathFromSrc", fqPackageName)
        fillFile(testDataFile)
        files.add(testDataFile)
    }

    override fun getFiles(): List<TestDataFile> = files
}

@Target(AnnotationTarget.CLASS, AnnotationTarget.TYPE, AnnotationTarget.FUNCTION)
annotation class AnalysisTestDslMarker

@AnalysisTestDslMarker
interface TestData {
    fun getFiles(): List<TestDataFile>
}

interface KtFileCreator {
    fun ktFile(
        pathFromSrc: String,
        fqPackageName: String = pathFromSrc.substringBeforeLast("/", missingDelimiterValue = "").replace("/", "."),
        fillFile: KotlinTestDataFile.() -> Unit,
    )
}

@AnalysisTestDslMarker
abstract class TestDataFile(val pathFromProjectRoot: String) {
    init {
        require(pathFromProjectRoot.startsWith("/"))
    }

    abstract fun getContents(): String
}

class KotlinTestDataFile(pathFromProjectRoot: String, fqPackageName: String) : TestDataFile(pathFromProjectRoot) {
    private var fileContents = "package $fqPackageName" + System.lineSeparator().repeat(2)

    operator fun String.unaryPlus() {
        fileContents += trimIndent() + System.lineSeparator()
    }

    override fun getContents(): String = fileContents
}
