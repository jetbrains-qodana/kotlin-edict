package edict.examples.listenernarrowing

import org.gradle.api.tasks.TaskContainer
import org.gradle.api.tasks.compile.JavaCompile

fun configureCompileTasks(tasks: TaskContainer, configure: (JavaCompile) -> Unit) {
    tasks.configureEach { task ->
        if (task is JavaCompile) configure(task)
    }
}
