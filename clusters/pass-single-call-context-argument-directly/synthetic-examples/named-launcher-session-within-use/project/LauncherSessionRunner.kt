import kotlin.system.exitProcess
import kotlin.time.measureTime

internal object TestDataManagerRunner {
    @JvmStatic
    fun main(args: Array<String>) {
        val totalTime = measureTime {
            val testDataPath = System.getProperty(TEST_DATA_MANAGER_OPTIONS_TEST_DATA_PATH)
            val testClassPattern = System.getProperty(TEST_DATA_MANAGER_OPTIONS_TEST_CLASS_PATTERN)
            val goldenOnly = System.getProperty(TEST_DATA_MANAGER_OPTIONS_GOLDEN_ONLY)?.toBooleanStrictOrNull() ?: false
            val incremental = System.getProperty(TEST_DATA_MANAGER_OPTIONS_INCREMENTAL)?.toBooleanStrictOrNull() ?: false
            val mode = TestDataManagerMode.currentModeOrNull
            if (mode == null) exitProcess(1)

            LauncherFactory.openSession().use { launcherSession ->
                discoverAndRunTests(testClassPattern, testDataPath, goldenOnly, incremental, launcherSession = launcherSession)
            }
        }
        println("Total time: $totalTime")
        exitProcess(0)
    }

    context(launcherSession: LauncherSession)
    private fun discoverAndRunTests(
        testClassPattern: String?,
        testDataPath: String?,
        goldenOnly: Boolean = false,
        incremental: Boolean = false,
    ) {
        val launcher = launcherSession.launcher
        launcher.discover(buildDiscoveryRequest(testClassPattern, testDataPath, goldenOnly))
    }

    private fun buildDiscoveryRequest(testClassPattern: String?, testDataPath: String?, goldenOnly: Boolean): LauncherDiscoveryRequest =
        error("Discovery request construction omitted")
}

interface LauncherDiscoveryRequest
class TestPlan
interface Launcher {
    fun discover(request: LauncherDiscoveryRequest): TestPlan
}
interface LauncherSession : AutoCloseable {
    val launcher: Launcher
    override fun close()
}
object LauncherFactory {
    @JvmStatic
    fun openSession(): LauncherSession = error("Launcher initialization omitted")
}

internal const val TEST_DATA_MANAGER_OPTIONS_PREFIX = "org.jetbrains.kotlin.testDataManager.options"
internal const val TEST_DATA_MANAGER_OPTIONS_MODE = "$TEST_DATA_MANAGER_OPTIONS_PREFIX.mode"
internal const val TEST_DATA_MANAGER_OPTIONS_TEST_DATA_PATH = "$TEST_DATA_MANAGER_OPTIONS_PREFIX.testDataPath"
internal const val TEST_DATA_MANAGER_OPTIONS_TEST_CLASS_PATTERN = "$TEST_DATA_MANAGER_OPTIONS_PREFIX.testClassPattern"
internal const val TEST_DATA_MANAGER_OPTIONS_GOLDEN_ONLY = "$TEST_DATA_MANAGER_OPTIONS_PREFIX.goldenOnly"
internal const val TEST_DATA_MANAGER_OPTIONS_INCREMENTAL = "$TEST_DATA_MANAGER_OPTIONS_PREFIX.incremental"

enum class TestDataManagerMode {
    CHECK,
    UPDATE;

    companion object {
        internal val currentModeOrNull: TestDataManagerMode?
            get() = when (System.getProperty(TEST_DATA_MANAGER_OPTIONS_MODE)?.lowercase()) {
                "check" -> CHECK
                "update" -> UPDATE
                else -> null
            }
    }
}
