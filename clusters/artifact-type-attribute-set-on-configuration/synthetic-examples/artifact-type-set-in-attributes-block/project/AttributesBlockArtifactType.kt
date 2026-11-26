class Attribute<T>

object ArtifactTypeDefinition {
    val ARTIFACT_TYPE_ATTRIBUTE = Attribute<String>()
}

const val WIT_ARTIFACT_TYPE = "org.jetbrains.kotlin.wasm.wit"

class AttributeContainer {
    fun <T> attribute(key: Attribute<T>, value: T) = Unit
}

class Configuration {
    fun attributes(configure: AttributeContainer.() -> Unit) {
        AttributeContainer().configure()
    }

    fun configure(action: Configuration.() -> Unit) = action()
}

fun configureArtifactType(configuration: Configuration) {
    configuration.configure {
        attributes {
            attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, WIT_ARTIFACT_TYPE)
        }
    }
}