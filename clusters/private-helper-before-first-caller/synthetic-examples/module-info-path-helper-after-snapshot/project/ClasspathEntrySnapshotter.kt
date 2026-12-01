package edict.examples.classpath

import java.io.Closeable
import java.io.File
import java.util.jar.Attributes
import java.util.jar.Manifest

object ClasspathEntrySnapshotter {
    data class Settings(
        val granularity: ClassSnapshotGranularity,
        val parseInlinedLocalClasses: Boolean,
        val expandTypeAliases: Boolean,
    )

    fun snapshot(
        classpathEntry: File,
        settings: Settings,
        metrics: BuildMetricsReporter<BuildTimeMetric, BuildPerformanceMetric> = DoNothingBuildMetricsReporter,
    ): ClasspathEntrySnapshot {
        DirectoryOrJarReader.create(classpathEntry).use { directoryOrJarReader ->
            val classSnapshots = LinkedHashMap<String, ClassSnapshot>()
            selectModuleInfoPath(directoryOrJarReader)?.let { moduleInfoPath ->
                snapshotModuleInfoClass(directoryOrJarReader.readBytes(moduleInfoPath), emptySet())?.let { moduleInfoSnapshot ->
                    classSnapshots[moduleInfoPath] = moduleInfoSnapshot
                }
            }
            return ClasspathEntrySnapshot(classSnapshots)
        }
    }

    /** Selects the `module-info.class` the compiler reads for this classpath entry, see [ModuleInfoClassSelection]. */
    private fun selectModuleInfoPath(reader: DirectoryOrJarReader): String? {
        val candidates = reader.getUnixStyleRelativePaths { path, isDirectory ->
            !isDirectory && (path == ModuleInfoClassSelection.MODULE_INFO_CLASS || path == MANIFEST_PATH || versionDirectoryName(path) != null)
        }
        return ModuleInfoClassSelection.select(
            rootModuleInfo = ModuleInfoClassSelection.MODULE_INFO_CLASS.takeIf { it in candidates },
            isJar = reader.isJar,
            isMultiRelease = {
                MANIFEST_PATH in candidates && ModuleInfoClassSelection.isMultiReleaseJar(
                    reader.readBytes(MANIFEST_PATH).inputStream().use { Manifest(it) }.mainAttributes
                )
            },
            versionedModuleInfos = {
                candidates.mapNotNull { path -> versionDirectoryName(path)?.let { it to path } }.toMap()
            },
        )
    }

    private fun versionDirectoryName(unixStyleRelativePath: String): String? {
        if (!unixStyleRelativePath.startsWith(VERSIONS_PREFIX) || !unixStyleRelativePath.endsWith("/${ModuleInfoClassSelection.MODULE_INFO_CLASS}")) return null
        return unixStyleRelativePath.substring(VERSIONS_PREFIX.length, unixStyleRelativePath.length - ModuleInfoClassSelection.MODULE_INFO_CLASS.length - 1)
            .takeIf { '/' !in it }
    }

    private const val MANIFEST_PATH = "META-INF/MANIFEST.MF"
    private const val VERSIONS_PREFIX = "META-INF/versions/"
}

private sealed interface DirectoryOrJarReader : Closeable {
    val isJar: Boolean
    fun getUnixStyleRelativePaths(filter: (unixStyleRelativePath: String, isDirectory: Boolean) -> Boolean): List<String>
    fun readBytes(unixStyleRelativePath: String): ByteArray

    companion object {
        fun create(directoryOrJar: File): DirectoryOrJarReader = TODO()
    }
}

enum class ClassSnapshotGranularity { CLASS_LEVEL, CLASS_MEMBER_LEVEL }
interface BuildTimeMetric
interface BuildPerformanceMetric
interface BuildMetricsReporter<in B : BuildTimeMetric, P : BuildPerformanceMetric>
object DoNothingBuildMetricsReporter : BuildMetricsReporter<BuildTimeMetric, BuildPerformanceMetric>
class ClasspathEntrySnapshot(val classSnapshots: LinkedHashMap<String, ClassSnapshot>)
sealed class ClassSnapshot
class ModuleInfoClassSnapshot : ClassSnapshot()
class FqName

fun snapshotModuleInfoClass(classContents: ByteArray, packages: Set<FqName>): ModuleInfoClassSnapshot? = TODO()

object ModuleInfoClassSelection {
    const val MODULE_INFO_CLASS: String = "module-info.class"

    fun isMultiReleaseJar(manifestAttributes: Attributes?): Boolean =
        manifestAttributes?.getValue("Multi-Release")?.equals("true", ignoreCase = true) == true

    fun <T : Any> select(
        rootModuleInfo: T?,
        isJar: Boolean,
        isMultiRelease: () -> Boolean,
        versionedModuleInfos: () -> Map<String, T>,
    ): T? {
        if (rootModuleInfo != null) return rootModuleInfo
        if (!isJar || !isMultiRelease()) return null
        return versionedModuleInfos().entries.mapNotNull { entry ->
            val version = entry.key.toIntOrNull()?.takeIf { it >= 9 } ?: return@mapNotNull null
            version to entry.value
        }.minByOrNull { it.first }?.second
    }
}
