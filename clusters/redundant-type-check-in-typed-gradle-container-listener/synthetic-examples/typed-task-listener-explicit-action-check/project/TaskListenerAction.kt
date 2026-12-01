package edict.examples.listeneraction

import org.gradle.api.Action
import org.gradle.api.tasks.TaskCollection
import org.gradle.api.tasks.compile.JavaCompile

fun configureCompileTasks(tasks: TaskCollection<JavaCompile>, configure: (JavaCompile) -> Unit) {
    tasks.configureEach(Action<JavaCompile> { task ->
        if (task is JavaCompile) configure(task)
    })
}
