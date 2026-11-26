class Attribute<T>

object ArtifactTypeDefinition {
    val ARTIFACT_TYPE_ATTRIBUTE = Attribute<String>()
}

const val WIT_ARTIFACT_TYPE = "org.jetbrains.kotlin.wasm.wit"

class AttributeContainer {
    fun <T> attribute(key: Attribute<T>, value: T) = Unit
}

class ArtifactViewConfiguration {
    val attributes = AttributeContainer()
}

class IncomingArtifacts {
    fun artifactView(configure: ArtifactViewConfiguration.() -> Unit) {
        ArtifactViewConfiguration().configure()
    }
}

class Configuration {
    val incoming = IncomingArtifacts()
    fun configure(action: Configuration.() -> Unit) = action()
}

fun configureDependency(configuration: Configuration) {
    configuration.configure {
        incoming.artifactView {
            attributes.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, WIT_ARTIFACT_TYPE)
        }
    }
}
