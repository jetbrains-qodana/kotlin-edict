@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MustRunOnChangesInGradle
@AndroidGradlePluginTests
class AbiValidationAndroidIT : KGPBaseTest() {
    @DisplayName("KT-78525 (KMP)")
    @GradleAndroidTest
    @MustRunOnChangesInBuildToolsApi
    fun testKmpCompatibilityWithBcv(
        gradleVersion: GradleVersion,
        agpVersion: String,
        jdkVersion: JdkVersions.ProvidedJdk,
    ) {
        kmpWithAndroidProject(gradleVersion, agpVersion, jdkVersion) {
            abiValidation()
            buildScriptInjection {
                kotlinMultiplatform.apply {
                    sourceSets.commonMain.get().compileSource("""class SimpleClass { fun method(): String = "Hello, world!" }""")
                }
            }
            build("updateKotlinAbi")

            val referenceMixedJvmDumpFile = referenceMixedJvmDumpFile()
            assertFileExists(referenceMixedJvmDumpFile)
            assertFileContains(referenceMixedJvmDumpFile.toPath(), "class SimpleClass")

            val referenceMixedAndroidDumpFile = referenceMixedAndroidDumpFile()
            assertFileExists(referenceMixedAndroidDumpFile)
            assertFileContains(referenceMixedAndroidDumpFile.toPath(), "class SimpleClass")

            build("checkKotlinAbi")
        }
    }
}

private annotation class Tag(val value: String)

@Tag("contract:Gradle")
annotation class MustRunOnChangesInGradle

@Tag("contract:BuildToolsApi")
annotation class MustRunOnChangesInBuildToolsApi

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@Tag("AndroidKGP")
annotation class AndroidGradlePluginTests

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class GradleAndroidTest

@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class DisplayName(val value: String)

@RequiresOptIn
@MustBeDocumented
annotation class ExperimentalAbiValidation

abstract class KGPBaseTest
abstract class GradleVersion
class JavaVersion
annotation class JdkVersions {
    class ProvidedJdk(val version: JavaVersion, val location: File)
}
class Path(val path: String)
class File(private val path: String) {
    fun toPath(): Path = Path(path)
}
open class GradleProject(val projectName: String)
class TestProject(projectName: String) : GradleProject(projectName)
class GradleProjectBuildScriptInjectionContext(val kotlinMultiplatform: KotlinMultiplatformExtension)
class KotlinMultiplatformExtension(val sourceSets: NamedDomainObjectContainer<KotlinSourceSet>)
interface NamedDomainObjectContainer<Element> {
    fun named(name: String): NamedDomainObjectProvider<Element>
}
interface NamedDomainObjectProvider<Element> {
    fun get(): Element
}
interface KotlinSourceSet
private val NamedDomainObjectContainer<KotlinSourceSet>.commonMain: NamedDomainObjectProvider<KotlinSourceSet>
    get() = named("commonMain")

internal fun KGPBaseTest.kmpWithAndroidProject(
    gradleVersion: GradleVersion,
    agpVersion: String,
    jdkVersion: JdkVersions.ProvidedJdk,
    buildCache: Boolean = false,
    configuration: TestProject.() -> Unit,
) {
    TestProject("base-kotlin-multiplatform-android-library").configuration()
}

internal fun GradleProject.abiValidation() {}
fun GradleProject.buildScriptInjection(injection: GradleProjectBuildScriptInjectionContext.() -> Unit) {}
fun KotlinSourceSet.compileSource(source: String) {}
fun TestProject.build(vararg buildArguments: String) {}
internal fun GradleProject.referenceMixedJvmDumpFile(): File = File("api/jvm/$projectName.api")
internal fun GradleProject.referenceMixedAndroidDumpFile(): File = File("api/android/$projectName.api")
fun assertFileExists(file: File) {}
fun assertFileContains(file: Path, expected: String) {}
private inline fun <Receiver> Receiver.apply(block: Receiver.() -> Unit): Receiver {
    block()
    return this
}
