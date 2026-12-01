package org.jetbrains.kotlin.arguments.description

import kotlin.properties.ReadOnlyProperty

val actualJsArguments by compilerArgumentsLevel(CompilerArgumentsLevelNames.jsArguments) {
    compilerArgument {
        name = "Xes-const-let"
        compilerName = "useEs6ConstLet"
        description =
            "Variables in generated JavaScript code are declared with 'let' or 'const' keywords instead of 'var'".asReleaseDependent()
        valueType = BooleanType.defaultFalse

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_20,
        )
        restrictedToCompilerPhase = KotlinCompilerPhase.BACKEND_COMPILATION
    }
}

object CompilerArgumentsLevelNames {
    const val jsArguments = "jsArguments"
}

@Suppress("EnumEntryName")
enum class KotlinReleaseVersion(val major: Int, val minor: Int, val patch: Int) {
    v2_5_0(2, 5, 0),
    v2_5_20(2, 5, 20);

    val releaseName: String = "$major.$minor.$patch"
}

enum class KotlinCompilerPhase {
    KLIB_COMPILATION, BACKEND_COMPILATION
}

data class KotlinReleaseVersionLifecycle(
    val introducedVersion: KotlinReleaseVersion,
    val stabilizedVersion: KotlinReleaseVersion? = null,
    val deprecatedVersion: KotlinReleaseVersion? = null,
    val removedVersion: KotlinReleaseVersion? = null,
)

data class ReleaseDependent<T>(
    val current: T,
    val valueInVersions: Map<ClosedRange<KotlinReleaseVersion>, T>,
)

internal fun <T> T.asReleaseDependent(): ReleaseDependent<T> = ReleaseDependent(this, emptyMap())

sealed interface KotlinArgumentValueType<T : Any> {
    val isNullable: ReleaseDependent<Boolean>
    val defaultValue: ReleaseDependent<T?>
    fun stringRepresentation(value: T?): String?
}

class BooleanType(
    override val isNullable: ReleaseDependent<Boolean> = true.asReleaseDependent(),
    override val defaultValue: ReleaseDependent<Boolean?> = null.asReleaseDependent(),
) : KotlinArgumentValueType<Boolean> {
    override fun stringRepresentation(value: Boolean?): String? = value?.toString()
    companion object
}

val BooleanType.Companion.defaultFalse: BooleanType
    get() = BooleanType(isNullable = false.asReleaseDependent(), defaultValue = false.asReleaseDependent())

@DslMarker
internal annotation class KotlinArgumentsDslMarker

data class KotlinCompilerArgument(
    val name: String,
    val description: ReleaseDependent<String>,
    val valueType: KotlinArgumentValueType<*>,
    val releaseVersionsMetadata: KotlinReleaseVersionLifecycle,
    val compilerName: String? = null,
    val restrictedToCompilerPhase: KotlinCompilerPhase? = null,
)

@KotlinArgumentsDslMarker
internal class KotlinCompilerArgumentBuilder {
    lateinit var name: String
    lateinit var description: ReleaseDependent<String>
    lateinit var valueType: KotlinArgumentValueType<*>
    var compilerName: String? = null
    var restrictedToCompilerPhase: KotlinCompilerPhase? = null
    private lateinit var releaseVersionsMetadata: KotlinReleaseVersionLifecycle

    fun lifecycle(
        introducedVersion: KotlinReleaseVersion,
        stabilizedVersion: KotlinReleaseVersion? = null,
        deprecatedVersion: KotlinReleaseVersion? = null,
        removedVersion: KotlinReleaseVersion? = null,
    ) {
        releaseVersionsMetadata = KotlinReleaseVersionLifecycle(introducedVersion, stabilizedVersion, deprecatedVersion, removedVersion)
    }

    fun build(): KotlinCompilerArgument = KotlinCompilerArgument(
        name, description, valueType, releaseVersionsMetadata, compilerName, restrictedToCompilerPhase,
    )
}

data class KotlinCompilerArgumentsLevel(val name: String, val arguments: Set<KotlinCompilerArgument>)

@KotlinArgumentsDslMarker
internal class KotlinCompilerArgumentsLevelBuilder(val name: String) {
    private val arguments = mutableSetOf<KotlinCompilerArgument>()

    fun compilerArgument(config: KotlinCompilerArgumentBuilder.() -> Unit) {
        val argumentBuilder = KotlinCompilerArgumentBuilder()
        config(argumentBuilder)
        arguments.add(argumentBuilder.build())
    }

    fun build(): KotlinCompilerArgumentsLevel = KotlinCompilerArgumentsLevel(name, arguments)
}

internal fun compilerArgumentsLevel(
    name: String,
    config: KotlinCompilerArgumentsLevelBuilder.() -> Unit,
) = ReadOnlyProperty<Any?, KotlinCompilerArgumentsLevel> { _, _ ->
    val levelBuilder = KotlinCompilerArgumentsLevelBuilder(name)
    config(levelBuilder)
    levelBuilder.build()
}
