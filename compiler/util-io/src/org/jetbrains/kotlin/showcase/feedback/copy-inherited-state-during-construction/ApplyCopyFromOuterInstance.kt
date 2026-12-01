package org.jetbrains.kotlin.showcase.feedback.copyInheritedStateDuringConstruction

private open class ApplyBaseSettings {
    protected var incremental = false

    protected open fun copyInheritedFrom(other: ApplyBaseSettings) {
        incremental = other.incremental
    }
}

private class ApplyLocalSettings : ApplyBaseSettings() {
    fun duplicate(): ApplyLocalSettings = ApplyLocalSettings().apply {
        copyInheritedFrom(this@ApplyLocalSettings)
    }
}
