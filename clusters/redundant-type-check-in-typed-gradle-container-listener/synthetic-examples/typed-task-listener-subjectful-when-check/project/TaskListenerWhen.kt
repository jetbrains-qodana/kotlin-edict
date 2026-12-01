package edict.examples.listenerwhen

import org.gradle.api.tasks.TaskCollection
import org.gradle.api.tasks.compile.JavaCompile

fun configureCompileTasks(tasks: TaskCollection<JavaCompile>, configure: (JavaCompile) -> Unit) {
    tasks.configureEach { task ->
        when (task) {
            is JavaCompile -> configure(task)
            else -> Unit
        }
    }
}
