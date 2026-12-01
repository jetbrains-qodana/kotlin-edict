package edict.examples.visibilityfallback

import kotlin.reflect.KProperty

private class Attribute<Value : Any> {
    private var value: Value? = null

    operator fun getValue(owner: Any?, property: KProperty<*>): Value? = value

    operator fun setValue(owner: Any?, property: KProperty<*>, newValue: Value?) {
        value = newValue
    }
}

private class VisibilityPolicy(val sharingEnabled: Boolean)

private class WorkspaceVisibility {
    private var policy: VisibilityPolicy? by Attribute<VisibilityPolicy>()

    fun initialize(policy: VisibilityPolicy) {
        this.policy = policy
    }

    fun allowsSharing(): Boolean = policy?.sharingEnabled ?: false
}
