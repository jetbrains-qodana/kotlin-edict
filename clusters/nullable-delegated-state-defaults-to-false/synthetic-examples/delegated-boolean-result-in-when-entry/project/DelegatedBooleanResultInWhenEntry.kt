package edict.examples.visibilitybranch

import kotlin.reflect.KProperty

private class Attribute<Value : Any> {
    private var value: Value? = null

    operator fun getValue(owner: Any?, property: KProperty<*>): Value? = value

    operator fun setValue(owner: Any?, property: KProperty<*>, newValue: Value?) {
        value = newValue
    }
}

private class VisibilityPolicy(val allowsInternalAccess: Boolean)

private class ModuleVisibility {
    private var policy: VisibilityPolicy? by Attribute<VisibilityPolicy>()

    fun initialize(policy: VisibilityPolicy) {
        this.policy = policy
    }

    fun canSeeInternals(sameModule: Boolean): Boolean = when {
        sameModule -> true
        else -> policy?.allowsInternalAccess == true
    }
}
