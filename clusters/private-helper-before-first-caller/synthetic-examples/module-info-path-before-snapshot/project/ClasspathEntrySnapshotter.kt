package org.jetbrains.kotlin.incremental.classpathDiff

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataOutputStream
import java.io.File

object ClasspathEntrySnapshotter {
    data class Settings(val granularity: ClassSnapshotGranularity, val parseInlinedLocalClasses: Boolean, val expandTypeAliases: Boolean)

    private fun isModuleInfoClassPath(unixStyleRelativePath: String): Boolean {
        val path = unixStyleRelativePath.lowercase()
        if (path == "module-info.class") return true
        if (!path.startsWith("meta-inf/versions/") || !path.endsWith("/module-info.class")) return false
        val version = path.removePrefix("meta-inf/versions/").removeSuffix("/module-info.class")
        return version.toIntOrNull() != null
    }

    fun snapshot(
        classpathEntry: File,
        settings: Settings,
        metrics: BuildMetricsReporter<BuildTimeMetric, BuildPerformanceMetric> = DoNothingBuildMetricsReporter,
    ): ClasspathEntrySnapshot {
        DirectoryOrJarReader.create(classpathEntry).use { directoryOrJarReader ->
            val moduleInfoPaths = directoryOrJarReader
                .getUnixStyleRelativePaths { path, isDirectory -> !isDirectory && isModuleInfoClassPath(path) }
            val moduleInfoHash = moduleInfoPaths.takeIf { it.isNotEmpty() }?.let { paths ->
                val buffer = ByteArrayOutputStream()
                DataOutputStream(buffer).use { out ->
                    for (path in paths) {
                        out.writeUTF(path)
                        out.write(directoryOrJarReader.readBytes(path))
                    }
                }
                buffer.toByteArray().hashToLong()
            }
            return ClasspathEntrySnapshot(classSnapshots = linkedMapOf(), moduleInfoHash = moduleInfoHash)
        }
    }
}

private sealed interface DirectoryOrJarReader : Closeable {
    fun getUnixStyleRelativePaths(filter: (unixStyleRelativePath: String, isDirectory: Boolean) -> Boolean): List<String>
    fun readBytes(unixStyleRelativePath: String): ByteArray

    companion object {
        fun create(directoryOrJar: File): DirectoryOrJarReader = TODO()
    }
}

enum class ClassSnapshotGranularity { CLASS_LEVEL, CLASS_MEMBER_LEVEL }
sealed class BuildTimeMetric
sealed class BuildPerformanceMetric
interface BuildMetricsReporter<in B : BuildTimeMetric, P : BuildPerformanceMetric>
object DoNothingBuildMetricsReporter : BuildMetricsReporter<BuildTimeMetric, BuildPerformanceMetric>
class ClasspathEntrySnapshot(val classSnapshots: LinkedHashMap<String, ClassSnapshot>, val moduleInfoHash: Long? = null)
sealed class ClassSnapshot
internal fun ByteArray.hashToLong(): Long = TODO()
