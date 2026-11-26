import ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE as artifactTypeAttribute

class Attribute<T>

object ArtifactTypeDefinition {
    val ARTIFACT_TYPE_ATTRIBUTE = Attribute<String>()
}

const val WIT_ARTIFACT_TYPE = "org.jetbrains.kotlin.wasm.wit"

class AttributeContainer {
    fun <T> attribute(key: Attribute<T>, value: T) = Unit
}

class Configuration {
    val attributes = AttributeContainer()
}

fun configureWithAlias(configuration: Configuration) {
    configuration.attributes.attribute(artifactTypeAttribute, WIT_ARTIFACT_TYPE)
}
