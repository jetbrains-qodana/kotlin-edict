class Attribute<T>

class ArtifactTypeDefinition {
    companion object {
        val ARTIFACT_TYPE_ATTRIBUTE = Attribute<String>()
    }
}

const val WIT_ARTIFACT_TYPE = "org.jetbrains.kotlin.wasm.wit"

class AttributeContainer {
    fun <T> attribute(key: Attribute<T>, value: T) = Unit
}

class Configuration {
    val attributes = AttributeContainer()
    fun configure(action: Configuration.() -> Unit) = action()
}

fun configureDirectly(configuration: Configuration) {
    configuration.configure {
        attributes.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, WIT_ARTIFACT_TYPE)
    }
}
