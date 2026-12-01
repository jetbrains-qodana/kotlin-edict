package edict.examples.listenerboundwhen

import org.gradle.api.tasks.TaskCollection
import org.gradle.api.tasks.compile.JavaCompile

fun configureCompileTasks(tasks: TaskCollection<JavaCompile>, configure: (JavaCompile) -> Unit) {
    tasks.configureEach {
        when (val task = it) {
            is JavaCompile -> configure(task)
            else -> Unit
        }
    }
}
