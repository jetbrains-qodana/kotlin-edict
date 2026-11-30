class TaskQueue {
    private class CallbackTask(val action: () -> Unit)
    private class QueueEntry(val task: CallbackTask)
    private val pending = mutableListOf<QueueEntry>()

    /**
     * First builds callbackTask from [onComplete], then wraps it in queueEntry,
     * and finally adds queueEntry to pending.
     */
    fun enqueue(onComplete: () -> Unit) {
        val callbackTask = CallbackTask(onComplete)
        val queueEntry = QueueEntry(callbackTask)
        pending.add(queueEntry)
    }
}
