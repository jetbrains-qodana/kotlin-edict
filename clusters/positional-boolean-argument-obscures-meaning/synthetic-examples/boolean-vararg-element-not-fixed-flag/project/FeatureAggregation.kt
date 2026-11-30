package review.booleanarguments

private fun anyFeatureEnabled(vararg flags: Boolean): Boolean = flags.any { it }

private fun effectiveFeatureState(extensionEnabled: Boolean): Boolean = anyFeatureEnabled(true, extensionEnabled)
