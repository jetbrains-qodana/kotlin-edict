class Attribute<T>

object ArtifactTypeDefinition {
    val ARTIFACT_TYPE_ATTRIBUTE = Attribute<String>()
}

const val WIT_ARTIFACT_TYPE = "org.jetbrains.kotlin.wasm.wit"

class AttributeContainer {
    fun <T> attribute(key: Attribute<T>, value: T) = Unit
}

open class Configuration {
    val attributes = AttributeContainer()
}

class DecoratedConfiguration : Configuration()

fun configureDecorated(configuration: DecoratedConfiguration) {
    configuration.attributes.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, WIT_ARTIFACT_TYPE)
}
