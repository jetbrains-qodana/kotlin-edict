package org.jetbrains.kotlin.arguments.description.examples

import kotlin.properties.ReadOnlyProperty

val actualJsArguments by compilerArgumentsLevel(CompilerArgumentsLevelNames.jsArguments) {
    compilerArgument {
        name = "Xes-const-let"
        compilerName = "useEs6ConstLet"
        description =
            "Variables in generated JavaScript code are declared with 'let' or 'const' keywords instead of 'var'".asReleaseDependent()
        valueType = BooleanType.defaultFalse

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
        restrictedToCompilerPhase = KotlinCompilerPhase.BACKEND_COMPILATION
    }
}

private object CompilerArgumentsLevelNames {
    const val jsArguments = "jsArguments"
}

@Suppress("EnumEntryName")
enum class KotlinReleaseVersion(val major: Int, val minor: Int, val patch: Int) {
    v2_5_0(2, 5, 0), v2_5_20(2, 5, 20),
}

enum class KotlinCompilerPhase { KLIB_COMPILATION, BACKEND_COMPILATION }

data class ReleaseDependent<T>(val current: T, val valueInVersions: Map<ClosedRange<KotlinReleaseVersion>, T>)
internal fun <T> T.asReleaseDependent() = ReleaseDependent(this, emptyMap())

sealed interface KotlinArgumentValueType<T : Any> {
    val isNullable: ReleaseDependent<Boolean>
    val defaultValue: ReleaseDependent<T?>
}

class BooleanType(
    override val isNullable: ReleaseDependent<Boolean>,
    override val defaultValue: ReleaseDependent<Boolean?>,
) : KotlinArgumentValueType<Boolean> {
    companion object
}

private val BooleanType.Companion.defaultFalse: BooleanType
    get() = BooleanType(false.asReleaseDependent(), false.asReleaseDependent())

data class KotlinReleaseVersionLifecycle(
    val introducedVersion: KotlinReleaseVersion,
    val stabilizedVersion: KotlinReleaseVersion? = null,
    val deprecatedVersion: KotlinReleaseVersion? = null,
    val removedVersion: KotlinReleaseVersion? = null,
)

data class KotlinCompilerArgument(
    val name: String,
    val compilerName: String?,
    val description: ReleaseDependent<String>,
    val valueType: KotlinArgumentValueType<*>,
    val releaseVersionsMetadata: KotlinReleaseVersionLifecycle,
    val restrictedToCompilerPhase: KotlinCompilerPhase?,
)

data class KotlinCompilerArgumentsLevel(val name: String, val arguments: Set<KotlinCompilerArgument>)

@DslMarker
internal annotation class KotlinArgumentsDslMarker

@KotlinArgumentsDslMarker
internal class KotlinCompilerArgumentBuilder {
    lateinit var name: String
    var compilerName: String? = null
    lateinit var description: ReleaseDependent<String>
    lateinit var valueType: KotlinArgumentValueType<*>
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

    fun build() = KotlinCompilerArgument(name, compilerName, description, valueType, releaseVersionsMetadata, restrictedToCompilerPhase)
}

@KotlinArgumentsDslMarker
internal class KotlinCompilerArgumentsLevelBuilder(private val name: String) {
    private val arguments = mutableSetOf<KotlinCompilerArgument>()

    fun compilerArgument(config: KotlinCompilerArgumentBuilder.() -> Unit) {
        arguments.add(KotlinCompilerArgumentBuilder().apply(config).build())
    }

    fun build() = KotlinCompilerArgumentsLevel(name, arguments.toSet())
}

internal fun compilerArgumentsLevel(
    name: String,
    config: KotlinCompilerArgumentsLevelBuilder.() -> Unit,
) = ReadOnlyProperty<Any?, KotlinCompilerArgumentsLevel> { _, _ ->
    KotlinCompilerArgumentsLevelBuilder(name).apply(config).build()
}
