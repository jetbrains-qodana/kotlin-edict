class OutputsBackupErrorHandlingTest {
    fun testInternallyTrackedCorrectnessAfterRecovery() {
        testCorrectnessAfterRecovery {
            trackedModule("basic-multimodule-project/module-1", icOptionsConfigAction = { it[BACKUP_CLASSES] = true; it[KEEP_IC_CACHES_IN_MEMORY] = true })
        }
    }

    private fun testCorrectnessAfterRecovery(test: () -> Unit) = test()

    private fun trackedModule(
        path: String,
        icOptionsConfigAction: (MutableMap<String, Boolean>) -> Unit,
    ) {
        icOptionsConfigAction(mutableMapOf("enabledFor:$path" to true))
    }
}

private const val BACKUP_CLASSES = "backupClasses"
private const val KEEP_IC_CACHES_IN_MEMORY = "keepIcCachesInMemory"
