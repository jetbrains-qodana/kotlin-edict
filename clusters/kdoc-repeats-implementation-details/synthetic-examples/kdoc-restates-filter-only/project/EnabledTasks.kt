data class Task(val enabled: Boolean)

/** Returns only enabled [Task] values. */
fun enabledTasks(tasks: List<Task>): List<Task> = tasks.filter { it.enabled }
