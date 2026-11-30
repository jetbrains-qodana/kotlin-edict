package examples.contextarguments

import kotlin.system.exitProcess
import kotlin.time.measureTime

private const val OPTIONS_PREFIX = "org.jetbrains.kotlin.testDataManager.options"
private const val TEST_DATA_MANAGER_OPTIONS_MODE = "$OPTIONS_PREFIX.mode"
private const val TEST_DATA_MANAGER_OPTIONS_TEST_DATA_PATH = "$OPTIONS_PREFIX.testDataPath"
private const val TEST_DATA_MANAGER_OPTIONS_TEST_CLASS_PATTERN = "$OPTIONS_PREFIX.testClassPattern"
private const val TEST_DATA_MANAGER_OPTIONS_GOLDEN_ONLY = "$OPTIONS_PREFIX.goldenOnly"
private const val TEST_DATA_MANAGER_OPTIONS_INCREMENTAL = "$OPTIONS_PREFIX.incremental"

private enum class TestDataManagerMode {
    CHECK, UPDATE;

    companion object {
        val currentModeOrNull: TestDataManagerMode?
            get() = when (System.getProperty(TEST_DATA_MANAGER_OPTIONS_MODE)?.lowercase()) {
                "check" -> CHECK
                "update" -> UPDATE
                else -> null
            }
    }
}

private interface LauncherSession : AutoCloseable {
    val launcher: Launcher
    override fun close()
}
private interface Launcher { fun discover(request: LauncherDiscoveryRequest): TestPlan }
private interface LauncherDiscoveryRequest
private class TestPlan
private object LauncherFactory { fun openSession(): LauncherSession = TODO() }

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
                context(launcherSession) {
                    discoverAndRunTests(testClassPattern, testDataPath, goldenOnly, incremental)
                }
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
        val request = buildDiscoveryRequest(testClassPattern, testDataPath, goldenOnly)
        val testPlan = launcher.discover(request)
        val discoveredTests = discoverTests(testPlan)
        if (discoveredTests.isEmpty()) return
        executeTestGroups(incremental, goldenOnly, launcher, discoveredTests)
    }

    private fun buildDiscoveryRequest(testClassPattern: String?, testDataPath: String?, goldenOnly: Boolean): LauncherDiscoveryRequest = TODO()
    private fun discoverTests(testPlan: TestPlan): List<DiscoveredTest> = TODO()

    context(_: LauncherSession)
    private fun executeTestGroups(incremental: Boolean, goldenOnly: Boolean, launcher: Launcher, discoveredTests: List<DiscoveredTest>): Unit = TODO()

    private class DiscoveredTest
}
