package edict.examples.previewcallbackcallee

@RequiresOptIn
annotation class PreviewScheduler

@PreviewScheduler
fun schedule(action: () -> Unit) = action()

@OptIn(PreviewScheduler::class)
fun startWorker() {
    schedule { println("Worker is ready") }
}
